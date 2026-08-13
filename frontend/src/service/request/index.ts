import type { AxiosResponse } from 'axios';
import type { RequestOption } from '@sa/axios';
import { BACKEND_ERROR_CODE, createFlatRequest } from '@sa/axios';
import { useAuthStore } from '@/store/modules/auth';
import { getServiceBaseURL } from '@/utils/service';
import { $t } from '@/locales';
import { getAuthorization, handleExpiredRequest, normalizeBackendMessage, showErrorMsg } from './shared';
import type { RequestInstanceState } from './type';

const isHttpProxy = import.meta.env.DEV && import.meta.env.VITE_HTTP_PROXY === 'Y';
const { baseURL } = getServiceBaseURL(import.meta.env, isHttpProxy);

function getFlatRequest(options: Partial<RequestOption<App.Service.Response>> = {}) {
  const request = createFlatRequest<App.Service.Response, RequestInstanceState>(
    {
      baseURL,
      headers: {
        apifoxToken: 'FY65Vng88xra_BveQ5E_4'
      }
    },
    {
      async onRequest(config) {
        const Authorization = getAuthorization();
        Object.assign(config.headers, { Authorization });

        return config;
      },
      onTokenRefresh(newToken) {
        
        const authStore = useAuthStore();
        authStore.setToken(newToken);
        console.log('🔄 Token automatically refreshed');
      },
      isBackendSuccess(response) {
        
        
        return String(response.data.code) === import.meta.env.VITE_SERVICE_SUCCESS_CODE;
      },
      async onBackendFail(response, instance) {
        console.log('%c [ 👉 onBackendFail 👈 ]-35', 'font-size:16px; background:#3cd735; color:#80ff79;', response);
        const authStore = useAuthStore();
        const responseCode = String(response.data.code);

        function handleLogout() {
          authStore.resetStore();
        }

        function logoutAndCleanup() {
          handleLogout();
          window.removeEventListener('beforeunload', handleLogout);

          request.state.errMsgStack = request.state.errMsgStack.filter(msg => msg !== response.data.message);
        }

        
        const logoutCodes = import.meta.env.VITE_SERVICE_LOGOUT_CODES?.split(',') || [];
        if (logoutCodes.includes(responseCode)) {
          handleLogout();
          return null;
        }

        
        const modalLogoutCodes = import.meta.env.VITE_SERVICE_MODAL_LOGOUT_CODES?.split(',') || [];
        if (modalLogoutCodes.includes(responseCode) && !request.state.errMsgStack?.includes(response.data.message)) {
          request.state.errMsgStack = [...(request.state.errMsgStack || []), response.data.message];

          
          window.addEventListener('beforeunload', handleLogout);

          window.$dialog?.error({
            title: $t('common.error'),
            content: response.data.message,
            positiveText: $t('common.confirm'),
            maskClosable: false,
            closeOnEsc: false,
            onPositiveClick() {
              logoutAndCleanup();
            },
            onClose() {
              logoutAndCleanup();
            }
          });

          return null;
        }

        
        
        const expiredTokenCodes = import.meta.env.VITE_SERVICE_EXPIRED_TOKEN_CODES?.split(',') || [];
        if (expiredTokenCodes.includes(responseCode)) {
          const success = await handleExpiredRequest(request.state);
          if (success) {
            const Authorization = getAuthorization();
            Object.assign(response.config.headers, { Authorization });

            return instance.request(response.config) as Promise<AxiosResponse>;
          }
        }

        return null;
      },
      transformBackendResponse(response) {
        return response.data.data;
      },
      onError(error) {
        

        if (error.code === 'ERR_CANCELED') return;

        let message = error.message;
        let backendErrorCode = '';
        const backendMessage = error.response?.data?.message;

        
        if (error.code && BACKEND_ERROR_CODE.split(',').includes(error.code)) {
          message = backendMessage || message;
          backendErrorCode = String(error.response?.data?.code || '');
        }

        message = normalizeBackendMessage(message);

        
        if (error.response?.status === 403) {
          const hasAuthorization = Boolean(getAuthorization());
          const hasBackendMessage = Boolean(backendMessage);

          if (hasAuthorization && !hasBackendMessage) {
            const authStore = useAuthStore();
            authStore.resetStore();
            return;
          }
        }

        
        const modalLogoutCodes = import.meta.env.VITE_SERVICE_MODAL_LOGOUT_CODES?.split(',') || [];
        if (modalLogoutCodes.includes(backendErrorCode)) {
          return;
        }

        
        const expiredTokenCodes = import.meta.env.VITE_SERVICE_EXPIRED_TOKEN_CODES?.split(',') || [];
        if (expiredTokenCodes.includes(backendErrorCode)) {
          return;
        }

        showErrorMsg(request.state, message);
      },
      ...options
    }
  );

  return request;
}

export const request = getFlatRequest();


export const fakePaginationRequest = getFlatRequest({
  transformBackendResponse(response) {
    return { data: response.data.data };
  }
});
