# Local broker

Single-node Kafka 3.9.1 in KRaft mode. The broker-init job sets ownership on the project volume for UID 1000. Only the broker volume is mounted there. The broker has no published host port. Plaintext is restricted to local development. Use TLS and scoped credentials before deploying to a shared environment.

The verification script creates a unique foundation.probe topic with one replica and one partition. It writes and reads a UUID and removes that test topic. Production event topics belong to Phase 4. See [event inventory](../../docs/DATABASE_SCHEMA.md).
