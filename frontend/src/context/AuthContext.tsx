import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import {
  hasSessionHint,
  loginUser,
  logoutUser,
  refreshSession,
  registerUser,
  setAccessToken,
  subscribeSessionExpired,
} from '../services/authApi';
import type { UserProfile } from '../types/api';

interface AuthContextValue {
  user: UserProfile | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string, displayName: string) => Promise<void>;
  logout: () => Promise<void>;
}

const DEFAULT_AUTH_CONTEXT: AuthContextValue = {
  user: null,
  loading: false,
  login: async () => {},
  register: async () => {},
  logout: async () => {},
};

const AuthContext = createContext<AuthContextValue>(DEFAULT_AUTH_CONTEXT);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState<boolean>(() => hasSessionHint());

  useEffect(() => {
    const unsubscribe = subscribeSessionExpired(() => setUser(null));
    if (!hasSessionHint()) {
      setLoading(false);
      return unsubscribe;
    }
    let active = true;
    void refreshSession().then((res) => {
      if (!active) return;
      setUser(res?.user ?? null);
      setLoading(false);
    });
    return () => {
      active = false;
      unsubscribe();
    };
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const res = await loginUser(email, password);
    setUser(res.user);
  }, []);

  const register = useCallback(async (email: string, password: string, displayName: string) => {
    const res = await registerUser(email, password, displayName);
    setUser(res.user);
  }, []);

  const logout = useCallback(async () => {
    setAccessToken(null);
    setUser(null);
    await logoutUser();
  }, []);

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  return useContext(AuthContext);
}
