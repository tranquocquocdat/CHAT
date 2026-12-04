FROM node:22-alpine
WORKDIR /app
COPY banking-mock/server.mjs banking-mock/server.mjs
COPY sacompay-chat-service/src/test/resources/fixtures/sacompay sacompay-chat-service/src/test/resources/fixtures/sacompay
COPY sacompay-chat-service/src/test/resources/fixtures/topup-settings.json sacompay-chat-service/src/test/resources/fixtures/topup-settings.json
ENV BANKING_MOCK_HOST=0.0.0.0 BANKING_MOCK_PORT=8092
USER node
CMD ["node", "banking-mock/server.mjs"]
