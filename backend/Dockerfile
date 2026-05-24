FROM python:3.11-slim

ENV PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY backend/pyproject.toml ./pyproject.toml
COPY backend/jemon ./jemon
RUN pip install --upgrade pip && pip install .

ENV JEMON_DATA_DIR=/data \
    JEMON_API_HOST=0.0.0.0 \
    JEMON_API_PORT=8000 \
    JEMON_EMBEDDER_BACKEND=fake

EXPOSE 8000
VOLUME ["/data"]

CMD ["python", "-m", "uvicorn", "jemon.main:app", "--host", "0.0.0.0", "--port", "8000"]
