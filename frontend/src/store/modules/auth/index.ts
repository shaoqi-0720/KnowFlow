import { computed, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';
import { defineStore } from 'pinia';
import { useLoading } from '@sa/hooks';
import { fetchGetUserInfo, fetchLogin, fetchLogout } from '@/service/api';
import { useRouterPush } from '@/hooks/common/router';
import { localStg } from '@/utils/storage';
import { SetupStoreId } from '@/enum';
import { $t } from '@/locales';
import { useRouteStore } from '../route';
import { useTabStore } from '../tab';
import { clearAuthStorage, getToken } from './shared';

export const useAuthStore = defineStore(SetupStoreId.Auth, () => {
  const route = useRoute();
  const routeStore = useRouteStore();
  const tabStore = useTabStore();
  const { toLogin, redirectFromLogin } = useRouterPush(false);
  const { loading: loginLoading, startLoading, endLoading } = useLoading();

  const token = ref(getToken());
  const defaultUserInfo: Api.Auth.UserInfo = {
    id: 0,
    username: '',
    role: 'USER',
    orgTags: [],
    primaryOrg: ''
  };

  const userInfo: Api.Auth.UserInfo = reactive({ ...defaultUserInfo });

  const isAdmin = computed(() => userInfo.role === 'ADMIN');

  
  const isStaticSuper = computed(() => {
    const { VITE_AUTH_ROUTE_MODE, VITE_STATIC_SUPER_ROLE } = import.meta.env;

    return VITE_AUTH_ROUTE_MODE === 'static' && userInfo.role === VITE_STATIC_SUPER_ROLE;
  });

  
  const isLogin = computed(() => Boolean(token.value));

  
  async function resetStore() {
    recordUserId();

    clearAuthStorage();
    token.value = '';
    Object.assign(userInfo, defaultUserInfo);
    useChatStore().handleAuthReset();

    if (!route.meta.constant) {
      await toLogin();
    }

    tabStore.cacheTabs();
    routeStore.resetStore();
  }

  
  function recordUserId() {
    if (!userInfo.id) {
      return;
    }

    
    localStg.set('lastLoginUserId', userInfo.id);
  }

  




  function checkTabClear(): boolean {
    if (!userInfo.id) {
      return false;
    }

    const lastLoginUserId = localStg.get('lastLoginUserId');

    
    if (!lastLoginUserId || lastLoginUserId !== userInfo.id) {
      localStg.remove('globalTabs');
      tabStore.clearTabs();

      localStg.remove('lastLoginUserId');
      return true;
    }

    localStg.remove('lastLoginUserId');
    return false;
  }

  






  async function login(userName: string, password: string, redirect = true) {
    startLoading();

    const { data: loginToken, error } = await fetchLogin(userName, password);

    if (!error) {
      const pass = await loginByToken(loginToken);

      if (pass) {
        
        const isClear = checkTabClear();
        let needRedirect = redirect;

        if (isClear) {
          
          needRedirect = false;
        }
        await redirectFromLogin(needRedirect);

        window.$notification?.success({
          title: $t('page.login.common.loginSuccess'),
          content: $t('page.login.common.welcomeBack', { userName: userInfo.username }),
          duration: 4500
        });

        endLoading();
        return true;
      }
    } else {
      resetStore();
    }

    endLoading();
    return false;
  }

  async function loginByToken(loginToken: Api.Auth.LoginToken) {
    
    localStg.set('token', loginToken.token);
    localStg.set('refreshToken', loginToken.refreshToken);

    
    const pass = await getUserInfo();

    if (pass) {
      token.value = loginToken.token;

      return true;
    }

    return false;
  }

  async function getUserInfo() {
    const { data: info, error } = await fetchGetUserInfo();

    if (!error) {
      
      Object.assign(userInfo, info);

      return true;
    }

    return false;
  }

  async function initUserInfo() {
    const hasToken = getToken();

    if (hasToken) {
      const pass = await getUserInfo();

      if (!pass) {
        resetStore();
      }
    }
  }

  
  function setToken(newToken: string) {
    token.value = newToken;
    localStg.set('token', newToken);
  }

  async function logout() {
    const { error } = await fetchLogout();
    if (!error) {
      resetStore();
      useKnowledgeBaseStore().$reset();
    }
  }

  return {
    token,
    userInfo,
    isStaticSuper,
    isLogin,
    isAdmin,
    loginLoading,
    resetStore,
    login,
    logout,
    initUserInfo,
    setToken
  };
});
