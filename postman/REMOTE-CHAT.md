# SAMI ChatPay - Remote Chat Postman

## Import

1. Import `SAMI-Remote-Chat.postman_collection.json`.
2. Import `SAMI-Remote-Chat.postman_environment.json`.
3. Chon environment **SAMI Remote Chat**.
4. Chay frontend o che do remote hoac dien thong tin Azure vao proxy config.

## Hai cach ket noi

### Qua Vite proxy, khuyen nghi cho demo

- `baseUrl = http://127.0.0.1:5173/remote-chat`
- Frontend inject `x-demo-passcode`, bearer token va `x-deviceid` tu server-side config.
- Trong environment, `remoteToken` va `demoPasscode` co the de trong vi proxy da xu ly.
- URL trong collection tuong ung voi `/remote-chat/sami/v1/...`.

### Goi truc tiep Azure

- `baseUrl = https://chat-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io`
- Dien `remoteToken`, `demoPasscode` va `deviceId` duoc cap phep.
- Khong commit token/passcode vao Git.

## Thu tu chay

Chay request 01 den 07 theo thu tu:

1. Health.
2. Mo phien; tu luu `chatId`.
3. Quick reply `qr:transfer_text`.
4. Gui text `6000d`.
5. Replay dung `client_message_id`.
6. Action `save` voi amount `7000`.
7. Lay lich su bang endpoint remote `GET .../messages`.

Remote API khong co local `DELETE /chats/{chatId}` va khong dung cu keyset `before/limit`. Lich su dung `after=<message_id>` neu can phan trang.

## Luu y

Collection khong chua passcode, API key hoac AI key. De khong lo token, dung Postman environment type `secret` va khong chia se environment output.
