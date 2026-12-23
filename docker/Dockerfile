FROM eclipse-temurin:21-jre

ARG APP_UID=1000
ARG APP_GID=1000

WORKDIR /opt/subtitle-finder

ADD subtitle-finder.tar.gz /opt/subtitle-finder/

RUN mkdir -p /opt/subtitle-finder/.embedded-httpd \
             /opt/subtitle-finder/.dreamwork-dsi-logging-service \
             /opt/subtitle-finder/logs \
             /opt/subtitle-finder/run \
             /opt/subtitle-finder/database \
             /opt/subtitle-finder/downloaded \
    && chmod +x /opt/subtitle-finder/bin/subtitle-finder.sh \
    && chown -R ${APP_UID}:${APP_GID} /opt/subtitle-finder

ENV LANG=C.UTF-8 \
    LC_ALL=C.UTF-8 \
    TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8" \
    MEDIA_ROOTS=/media

EXPOSE 2280

ENTRYPOINT ["/opt/subtitle-finder/bin/subtitle-finder.sh", "run"]
