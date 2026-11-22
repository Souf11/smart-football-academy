interface PaymentResult {
  status: 'succeeded' | 'failed';
  error?: { message: string };
}

export interface PaymentElement {
  mount(): Promise<void>;
  confirm(): Promise<PaymentResult>;
  destroy(): void;
}

type PaymentLibrary = (publicKey: string, options: { locale: 'fr' }) => {
  elements(options: { token: string; container: HTMLElement; gateways: string[] }): PaymentElement;
};

const providerWindow = window as Window & { yp?: PaymentLibrary };
let loading: Promise<PaymentLibrary> | undefined;

export function loadPaymentLibrary(): Promise<PaymentLibrary> {
  if (providerWindow.yp) return Promise.resolve(providerWindow.yp);
  loading ??= new Promise<PaymentLibrary>((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://youcanpay.com/yp.js';
    script.async = true;
    script.onload = () => {
      if (providerWindow.yp) resolve(providerWindow.yp);
      else reject(new Error('Le formulaire YouCan Pay est indisponible.'));
    };
    script.onerror = () => reject(new Error('Impossible de charger YouCan Pay.'));
    document.head.append(script);
  }).catch((error) => {
    loading = undefined;
    throw error;
  });
  return loading;
}
