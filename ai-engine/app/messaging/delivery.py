import json
import time
import logging
import os
from pathlib import Path
from uuid import UUID
import httpx
from confluent_kafka import Consumer, Producer, KafkaException, KafkaError
from confluent_kafka.admin import AdminClient, NewTopic


def deliver(handler, client, payload, attempts=3):
    for attempt in range(attempts):
        try:
            data = json.loads(payload)
            for field in (
                "organization_id",
                "project_id",
                "event_id",
                "correlation_id",
            ):
                UUID(data[field])
            if data["event_version"] != 1:
                raise ValueError()
            handler(client, data)
            return None
        except httpx.HTTPStatusError as e:
            if e.response.status_code == 410:
                return None
            reason = "http_" + str(e.response.status_code)
            if e.response.status_code < 500 and e.response.status_code != 429:
                return reason
        except (TimeoutError, httpx.TransportError):
            reason = "network"
        except (TypeError, AttributeError, ValueError, KeyError):
            return "invalid_event"
        except Exception as e:
            reason = type(e).__name__
        if attempt + 1 < attempts:
            time.sleep(0.5 * 2**attempt)
    return reason


def consume(topic, handler, group):
    bootstrap = os.getenv("KAFKA_BOOTSTRAP", "kafka:9092")
    dlq = topic + ".dead"
    if os.getenv("CREATE_LOCAL_TOPICS") == "true":
        admin = AdminClient({"bootstrap.servers": bootstrap})
        futures = admin.create_topics(
            [NewTopic(t, num_partitions=1, replication_factor=1) for t in (topic, dlq)],
            request_timeout=30,
        )
        for future in futures.values():
            try:
                future.result()
            except KafkaException as error:
                if error.args[0].code() != KafkaError.TOPIC_ALREADY_EXISTS:
                    raise
    consumer = Consumer(
        {
            "bootstrap.servers": bootstrap,
            "group.id": "sentinel." + group + "." + topic,
            "enable.auto.commit": False,
            "auto.offset.reset": "earliest",
            "max.poll.interval.ms": 600000,
        }
    )
    producer = Producer(
        {
            "bootstrap.servers": bootstrap,
            "enable.idempotence": True,
            "message.timeout.ms": 15000,
        }
    )
    consumer.subscribe([topic])
    missing_since = None
    heartbeat = Path("/tmp/monitor-ready")
    heartbeat.unlink(missing_ok=True)
    try:
        with httpx.Client(
            base_url=os.getenv("API_URL", "http://api:8080"),
            timeout=30,
            trust_env=False,
            headers={
                "X-Service-Token": os.environ["SERVICE_TOKEN"],
                "X-Sentinel-Request": "1",
            },
        ) as client:
            while True:
                msg = consumer.poll(1)
                if consumer.assignment() and (msg is None or not msg.error()):
                    heartbeat.touch()
                    missing_since = None
                elif missing_since is None:
                    missing_since = time.monotonic()
                elif time.monotonic() - missing_since >= 150:
                    raise RuntimeError("Kafka assignment unavailable for 150 seconds")
                if msg is None or msg.error():
                    continue
                reason = deliver(handler, client, msg.value())
                if reason:
                    failure = dict(
                        topic=topic,
                        partition=msg.partition(),
                        offset=msg.offset(),
                        reason=reason,
                    )
                    acks = []
                    producer.produce(
                        dlq,
                        json.dumps(failure).encode(),
                        on_delivery=lambda err, m: acks.append(err),
                    )
                    if producer.flush(20) or acks != [None]:
                        raise RuntimeError("Dead-letter delivery failed")
                    logging.error(json.dumps(failure))
                consumer.commit(message=msg, asynchronous=False)
    finally:
        consumer.close()
