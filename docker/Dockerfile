FROM eclipse-temurin:21-jre

ARG APP_UID=1000
ARG APP_GID=1000

RUN apt-get update \
    && apt-get install -y --no-install-recommends nginx \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /opt/subtitle-finder

ADD subtitle-finder.tar.gz /opt/subtitle-finder/
ADD subtitle-finder-frontend.tar.gz /usr/share/nginx/html/subtitle-finder/
COPY docker/nginx.conf /etc/nginx/nginx.conf
COPY docker/entrypoint.sh /opt/subtitle-finder/bin/entrypoint.sh

RUN mkdir -p /opt/subtitle-finder/.embedded-httpd \
             /opt/subtitle-finder/.dreamwork-dsi-logging-service \
             /opt/subtitle-finder/logs \
             /opt/subtitle-finder/run \
             /opt/subtitle-finder/database \
             /opt/subtitle-finder/downloaded \
             /tmp/nginx \
    && chmod +x /opt/subtitle-finder/bin/subtitle-finder.sh /opt/subtitle-finder/bin/entrypoint.sh \
    && chown -R ${APP_UID}:${APP_GID} /opt/subtitle-finder /usr/share/nginx/html/subtitle-finder /tmp/nginx \
    && chmod 1777 /tmp/nginx

ENV LANG=C.UTF-8 \
    LC_ALL=C.UTF-8 \
    TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8" \
    MEDIA_ROOTS=/media

EXPOSE 2280

ENTRYPOINT ["/opt/subtitle-finder/bin/entrypoint.sh"]
