export interface Checkout { id:string; checkout_url:string; amount_usd:string; order_amount_usd?:string; customer_fee_usd?:string; order_reference:string; status?:string; invoiceId?:string|null; network?:string|null; assetId?:string|null; cryptoAmount?:string|null; }
export interface WebhookEvent {id:string;type:string;projectId:string;createdAt:string;data:Record<string,unknown>;environment?:string;livemode?:boolean;}
export declare function usd(value:string):string;
export declare function signRequest(secret:string,timestamp:string,nonce:string,method:string,path:string,rawBody?:string|Uint8Array,idempotencyKey?:string):string;
export declare function verifyWebhook(rawBody:string|Uint8Array,headers:Record<string,string|undefined>,options:{secret:string;projectId:string;now?:number}):WebhookEvent;
export declare function assertPaidCheckout(checkout:Checkout,expected:{id:string;orderReference:string;amountUsd:string}):'paid'|'review';
export declare class PaySig {constructor(options:{apiKey:string;apiSecret:string;fetch?:typeof globalThis.fetch});createCheckout(input:{amountUsd:string;orderReference:string;idempotencyKey:string}):Promise<Checkout>;getCheckout(id:string):Promise<Checkout>;}
