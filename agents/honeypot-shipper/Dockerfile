FROM python:3.14-slim
# /state exists and belongs to the user, so a new volume mounted there is writable.
RUN useradd --uid 10001 --no-create-home shipper && mkdir /state && chown 10001 /state
COPY shipper.py /app/shipper.py
USER 10001
ENV PYTHONUNBUFFERED=1
CMD ["python", "/app/shipper.py"]
