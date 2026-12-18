FROM python:3.12-slim
WORKDIR /srv
RUN pip install --no-cache-dir uv==0.9.2
COPY pyproject.toml uv.lock ./
RUN --mount=type=cache,target=/root/.cache/uv UV_HTTP_TIMEOUT=180 UV_CONCURRENT_DOWNLOADS=2 uv sync --frozen --no-dev
COPY app app
USER 10001
CMD [".venv/bin/uvicorn","app.main:app","--host","0.0.0.0","--port","8000","--no-access-log"]
