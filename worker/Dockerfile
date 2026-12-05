FROM python:3.11-slim
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/*
COPY requirements-api.txt /tmp/requirements-api.txt
COPY requirements-train.txt /tmp/requirements-train.txt
RUN pip install --no-cache-dir --index-url https://download.pytorch.org/whl/cpu -r /tmp/requirements-train.txt \
    && pip install --no-cache-dir -r /tmp/requirements-api.txt
COPY onepipe /app/onepipe
COPY worker /app/worker
ENV PYTHONPATH=/app
EXPOSE 8001
CMD ["uvicorn", "worker.main:app", "--host", "0.0.0.0", "--port", "8001"]
