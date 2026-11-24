FROM node:22-alpine
WORKDIR /app
COPY banking-mock/server.mjs banking-mock/server.mjs
COPY chat-service/src/main/resources/fixtures/sacompay chat-service/src/main/resources/fixtures/sacompay
COPY chat-service/src/main/resources/fixtures/topup-settings.json chat-service/src/main/resources/fixtures/topup-settings.json
ENV BANKING_MOCK_HOST=0.0.0.0 BANKING_MOCK_PORT=8092
USER node
CMD ["node", "banking-mock/server.mjs"]
