docker-compose build solilo-web solilo-api
docker-compose rm -sf solilo-web solilo-api
docker-compose up -d --no-deps solilo-web solilo-api
