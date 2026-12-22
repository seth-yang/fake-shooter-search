FROM eclipse-temurin:21-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends nginx \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /opt/subtitle-finder

COPY backend/src/main/bin/ ./bin/
COPY backend/src/main/conf/ ./conf/
COPY backend/target/dist/lib/ ./lib/
COPY subtitle-finder/dist/ /usr/share/nginx/html/subtitle-finder/
COPY docker/nginx.conf /etc/nginx/nginx.conf
COPY docker/entrypoint.sh ./bin/entrypoint.sh

RUN chmod +x /opt/subtitle-finder/bin/subtitle-finder.sh /opt/subtitle-finder/bin/entrypoint.sh \
    && mkdir -p /tmp/nginx \
    && chmod 1777 /tmp/nginx

ENV LANG=C.UTF-8 \
    LC_ALL=C.UTF-8 \
    TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8" \
    MEDIA_ROOTS=/media

EXPOSE 2280

ENTRYPOINT ["/opt/subtitle-finder/bin/entrypoint.sh"]
