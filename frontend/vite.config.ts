import { defineConfig, loadEnv, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import { createRemoteAuth, RemoteAuthError } from './remote-auth';

function remoteAuthPlugin(auth: ReturnType<typeof createRemoteAuth>): Plugin {
  return {
    name: 'remote-demo-auth',
    configureServer(server) {
      server.middlewares.use('/remote-chat', async (req, res, next) => {
        try {
          if (!req.url?.startsWith('/demo/v1/access'))
            req.headers.authorization = `Bearer ${await auth.getToken()}`;
          next();
        } catch (error) {
          const failure =
            error instanceof RemoteAuthError
              ? error
              : new RemoteAuthError(
                  503,
                  'REMOTE_AUTH_UNAVAILABLE',
                  'Chưa kết nối được dịch vụ xác thực demo.',
                );
          res.statusCode = failure.status;
          res.setHeader('Content-Type', 'application/json;charset=UTF-8');
          res.end(
            JSON.stringify({
              code: failure.code,
              message: failure.message,
              retryable: failure.status >= 500,
            }),
          );
        }
      });
    },
  };
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '');
  const chatUrl =
    env.REMOTE_CHAT_URL ||
    'https://chat-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io';
  const auth = createRemoteAuth({
    chatUrl,
    passcode: env.REMOTE_CHAT_PASSCODE,
    staticToken: env.REMOTE_CHAT_TOKEN,
    identityUrl: env.REMOTE_IDENTITY_URL,
    customerId: env.REMOTE_CUSTOMER_ID,
  });
  return {
    plugins: [react(), remoteAuthPlugin(auth)],
    server: {
      port: 5173,
      proxy: {
        '/remote-chat': {
          target: chatUrl,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/remote-chat/, ''),
          headers: {
            ...(env.REMOTE_CHAT_PASSCODE ? { 'x-demo-passcode': env.REMOTE_CHAT_PASSCODE } : {}),
            ...(env.REMOTE_CHAT_DEVICE_ID ? { 'x-deviceid': env.REMOTE_CHAT_DEVICE_ID } : {}),
          },
        },
        '/sami': { target: env.BACKEND_URL || 'http://localhost:8080', changeOrigin: true, xfwd: true },
      },
    },
  };
});
