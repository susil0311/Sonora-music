FROM python:3.12-slim
WORKDIR /srv/sonora
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && mkdir /data && chown 10001:10001 /data
COPY service.py rooms.py ./
ENV BIND=0.0.0.0 PORT=8080 DB_FILE=/data/sonora.db PYTHONDONTWRITEBYTECODE=1
USER 10001:10001
EXPOSE 8080
CMD ["python", "service.py"]
