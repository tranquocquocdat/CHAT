FROM node:22-alpine
WORKDIR /app/ai-mock
COPY ai-mock/package*.json ./
RUN npm ci --omit=dev --no-audit --no-fund
COPY ai-mock/ ./
COPY contracts/ /app/contracts/
COPY chat-service/src/main/resources/fixtures/sacompay/banks.json /app/chat-service/src/main/resources/fixtures/sacompay/banks.json
EXPOSE 8091
CMD ["node", "server.mjs"]
