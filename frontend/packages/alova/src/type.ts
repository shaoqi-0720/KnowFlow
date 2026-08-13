import type { AlovaGenerics, AlovaOptions, AlovaRequestAdapter, Method, ResponseCompleteHandler } from 'alova';

export type CustomAlovaConfig<AG extends AlovaGenerics> = Omit<
  AlovaOptions<AG>,
  'statesHook' | 'beforeRequest' | 'responded' | 'requestAdapter'
> & {
  
  requestAdapter?: AlovaRequestAdapter<AG['RequestConfig'], AG['Response'], AG['ResponseHeader']>;
};

export interface RequestOptions<AG extends AlovaGenerics> {
  






  onRequest?: AlovaOptions<AG>['beforeRequest'];
  




  isBackendSuccess: (response: AG['Response']) => Promise<boolean>;

  
  tokenRefresher?: {
    
    isExpired(response: AG['Response'], Method: Method<AG>): Promise<boolean> | boolean;
    
    handler(response: AG['Response'], Method: Method<AG>): Promise<void>;
  };

  
  onComplete?: ResponseCompleteHandler<AG>;

  






  onError?: (error: any, response: AG['Response'] | null, methodInstance: Method<AG>) => any | Promise<any>;
  




  transformBackendResponse: (response: AG['Response']) => any;
}
