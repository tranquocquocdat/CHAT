/** Development-server only. Never import this module into browser source. */
type Options={chatUrl:string;passcode?:string;staticToken?:string;identityUrl?:string;customerId?:string;fetch?:typeof fetch;now?:()=>number};
export class RemoteAuthError extends Error {
  constructor(public readonly status:number,public readonly code:string,message:string){super(message);}
}
function expiry(token:string):number{
  try{const part=token.split('.')[1].replace(/-/g,'+').replace(/_/g,'/');const raw=atob(part.padEnd(Math.ceil(part.length/4)*4,'='));const claims=JSON.parse(new TextDecoder().decode(Uint8Array.from(raw,c=>c.charCodeAt(0))));return typeof claims.exp==='number'?claims.exp*1000:0;}catch{return 0;}
}
export function createRemoteAuth(options:Options){
  const send=options.fetch??globalThis.fetch,now=options.now??Date.now;
  let cached=options.staticToken||'',expires=expiry(cached),accessUntil=0,inflight:Promise<string>|null=null;
  const current=()=>Boolean(cached)&&expires>now()+30000;
  async function load():Promise<string>{
    if(accessUntil<=now()){
      const response=await send(options.chatUrl.replace(/\/+$/,'')+'/demo/v1/access',{
        headers:options.passcode?{'x-demo-passcode':options.passcode}:{},signal:AbortSignal.timeout(20000),
      });
      if(!response.ok)throw new RemoteAuthError(response.status,'REMOTE_ACCESS_DENIED','Passcode demo chưa được chấp nhận.');
      // 204 accepts the passcode; it is deliberately not treated as a token response.
      accessUntil=now()+60000;
    }
    if(current())return cached;
    if(!options.identityUrl)throw new RemoteAuthError(401,'REMOTE_TOKEN_EXPIRED','Token đã hết hạn. Cần cấu hình API cấp token demo hoặc cập nhật token.');
    const response=await send(options.identityUrl,{method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify({customer_id:options.customerId||'demo-001'}),signal:AbortSignal.timeout(20000)});
    if(!response.ok)throw new RemoteAuthError(503,'REMOTE_LOGIN_FAILED','Chưa lấy được token từ dịch vụ identity demo.');
    const data=await response.json() as {access_token?:unknown;expires_in?:unknown};
    if(typeof data.access_token!=='string'||!data.access_token)throw new RemoteAuthError(503,'REMOTE_TOKEN_INVALID','Dịch vụ identity không trả token hợp lệ.');
    const until=expiry(data.access_token)||(typeof data.expires_in==='number'?now()+data.expires_in*1000:0);
    if(until<=now()+30000)throw new RemoteAuthError(503,'REMOTE_TOKEN_INVALID','Dịch vụ identity trả token đã hết hạn hoặc không có thời hạn hợp lệ.');
    cached=data.access_token;expires=until;return cached;
  }
  return {getToken():Promise<string>{
    if(current()&&accessUntil>now())return Promise.resolve(cached);
    if(!inflight)inflight=load().catch(error=>{throw error instanceof RemoteAuthError?error:new RemoteAuthError(503,'REMOTE_AUTH_UNAVAILABLE','Chưa kết nối được dịch vụ xác thực demo.');}).finally(()=>{inflight=null;});
    return inflight;
  }};
}
