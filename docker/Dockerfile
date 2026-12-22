FROM eclipse-temurin:21-jre

WORKDIR /opt/subtitle-finder

COPY backend/src/main/bin/ ./bin/
COPY backend/src/main/conf/ ./conf/
COPY backend/target/dist/lib/ ./lib/
COPY subtitle-finder/dist/ ./webapp/

RUN chmod +x /opt/subtitle-finder/bin/subtitle-finder.sh

ENV LANG=C.UTF-8 \
    LC_ALL=C.UTF-8 \
    TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx512m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8" \
    MEDIA_ROOTS=/media

EXPOSE 56789

ENTRYPOINT ["bash", "/opt/subtitle-finder/bin/subtitle-finder.sh"]
CMD ["run"]
