import {usd,assertPaidCheckout} from './paysig-server/index.mjs';

/** Framework-independent example. Implement the store hooks using real DB locks/transactions. */
export class MobileCheckoutService {
  constructor({paySig,store}) {
    if(!paySig||!store?.withAuthorizedOrder)throw Error('Configure the merchant backend and order store.');
    this.paySig=paySig;this.store=store;
  }
  #match(checkout,order){
    if(order.currency!=='USD'||checkout.id!==order.checkoutId||checkout.order_reference!==order.reference||usd(checkout.order_amount_usd??checkout.amount_usd)!==usd(order.amountUsd))throw Error('Checkout does not match the saved order.');
  }
  async prepare(userId,orderId,idempotencyKey){
    return this.store.withAuthorizedOrder(userId,orderId,async order=>{
      // Price, reference, ownership and stable key come from the server's order database.
      if(order.currency!=='USD'||order.id!==orderId||order.idempotencyKey!==idempotencyKey)throw Error('Order or request key mismatch.');
      if(!order.checkoutId){
        const checkout=await this.paySig.createCheckout({amountUsd:usd(order.amountUsd),orderReference:order.reference,idempotencyKey:order.idempotencyKey});
        if(checkout.order_reference!==order.reference||usd(checkout.order_amount_usd??checkout.amount_usd)!==usd(order.amountUsd))throw Error('Created checkout does not match the saved order.');
        if(!/^[a-f0-9-]{36}$/i.test(checkout.id)||!/^https:\/\/checkout\.paysig\.io\/c\/[a-f0-9]{64}$/.test(checkout.checkout_url))throw Error('Invalid checkout response.');
        await order.saveCheckout(checkout.id,checkout.checkout_url);
        order.checkoutId=checkout.id;order.checkoutUrl=checkout.checkout_url;
      }
      this.#match(await this.paySig.getCheckout(order.checkoutId),order);
      return {orderId:order.id,checkoutId:order.checkoutId,checkoutUrl:order.checkoutUrl,orderReference:order.reference,amountUsd:usd(order.amountUsd),idempotencyKey:order.idempotencyKey};
    });
  }
  async refresh(userId,orderId){
    return this.store.withAuthorizedOrder(userId,orderId,async order=>{
      if(!order.checkoutId)throw Error('No checkout exists for this order.');
      const checkout=await this.paySig.getCheckout(order.checkoutId);this.#match(checkout,order);
      if(checkout.status==='paid'){
        assertPaidCheckout(checkout,{id:order.checkoutId,orderReference:order.reference,amountUsd:order.amountUsd});
        // Must be a durable, atomic once-only transition. Also use it from your webhook handler.
        await order.fulfillOnce(order.checkoutId);
      }
      // Partial/late/expired/unknown never fulfil an order automatically.
      return {checkoutId:order.checkoutId,orderReference:order.reference,amountUsd:usd(order.amountUsd),status:checkout.status};
    });
  }
}
