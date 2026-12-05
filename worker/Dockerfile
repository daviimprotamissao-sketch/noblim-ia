FROM python:3.11-slim
WORKDIR /app
COPY requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir -r /app/requirements.txt
COPY onepipe /app/onepipe
COPY worker /app/worker
ENV PYTHONPATH=/app
EXPOSE 8001
CMD ["uvicorn", "worker.main:app", "--host", "0.0.0.0", "--port", "8001"]
