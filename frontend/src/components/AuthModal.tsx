import React, { useState, useEffect, useCallback, useRef } from 'react';
import {
  Lock,
  Mail,
  User,
  AlertCircle,
  CheckCircle2,
  X,
  Eye,
  EyeOff,
  ShieldCheck,
  RefreshCw,
  KeyRound,
  ArrowRight,
  Send,
  Key,
} from 'lucide-react';
import {
  loginApi,
  registerApi,
  verifyEmailApi,
  resendVerificationCodeApi,
  forgotPasswordApi,
  resetPasswordApi,
  fetchCaptchaApi,
  AuthApiException,
} from '../services/authApi';
import { useAuth } from '../context/AuthContext';
import { CaptchaChallenge } from '../types/auth';
import {
  trackAuthModalOpen,
  trackSignUpCompleted,
  trackLoginCompleted
} from '../services/telemetryService';

interface AuthModalProps {
  isOpen: boolean;
  onClose: () => void;
  defaultMode?: 'login' | 'register';
}

type AuthMode = 'login' | 'register' | 'verify' | 'forgot' | 'reset';

export const AuthModal: React.FC<AuthModalProps> = ({
  isOpen,
  onClose,
  defaultMode = 'login',
}) => {
  const [mode, setMode] = useState<AuthMode>(defaultMode);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [verificationCode, setVerificationCode] = useState('');
  const [resetCode, setResetCode] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [resendingCode, setResendingCode] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [slowServerNotice, setSlowServerNotice] = useState(false);

  // Monitora cold start do servidor em nuvem (Render/Railway) após 2s de carregamento
  useEffect(() => {
    let timer: any;
    if (loading) {
      timer = setTimeout(() => {
        setSlowServerNotice(true);
      }, 2000);
    } else {
      setSlowServerNotice(false);
    }
    return () => clearTimeout(timer);
  }, [loading]);

  // Estado do CAPTCHA visual assinado pelo servidor (HMAC-SHA256)
  const [captcha, setCaptcha] = useState<CaptchaChallenge | null>(null);
  const [captchaAnswer, setCaptchaAnswer] = useState('');
  const [loadingCaptcha, setLoadingCaptcha] = useState(false);
  const [captchaError, setCaptchaError] = useState(false);
  const captchaAbortRef = useRef<AbortController | null>(null);

  const { login } = useAuth();

  const loadCaptcha = useCallback(async (forceRefresh = true) => {
    if (captchaAbortRef.current) {
      captchaAbortRef.current.abort();
    }
    const controller = new AbortController();
    captchaAbortRef.current = controller;

    setLoadingCaptcha(true);
    setCaptchaError(false);
    setCaptchaAnswer('');
    try {
      const challenge = await fetchCaptchaApi(forceRefresh, controller.signal);
      if (!controller.signal.aborted && challenge) {
        setCaptcha(challenge);
      }
    } catch (err: any) {
      if (err?.name !== 'AbortError' && !controller.signal.aborted) {
        setCaptchaError(true);
      }
    } finally {
      if (!controller.signal.aborted) {
        setLoadingCaptcha(false);
      }
    }
  }, []);

  // Carrega o CAPTCHA apenas para cadastro (register) ou recuperação (forgot)
  // O modo de login não exige CAPTCHA, permitindo entrada imediata sem bloqueios ou telas de espera
  useEffect(() => {
    if (isOpen && (mode === 'register' || mode === 'forgot')) {
      loadCaptcha(false);
    }
    return () => {
      if (captchaAbortRef.current) {
        captchaAbortRef.current.abort();
      }
    };
  }, [isOpen, mode, loadCaptcha]);

  // Sincroniza o modo e reseta campos sempre que o modal abre ou o defaultMode é alterado
  useEffect(() => {
    if (isOpen) {
      setMode(defaultMode);
      setErrorMessage(null);
      setFieldErrors({});
      setSuccessMessage(null);
      setPassword('');
      setConfirmPassword('');
      setVerificationCode('');
      setResetCode('');
      setCaptchaAnswer('');
      trackAuthModalOpen(defaultMode);
    } else {
      setErrorMessage(null);
      setFieldErrors({});
      setSuccessMessage(null);
      setVerificationCode('');
      setResetCode('');
      setCaptchaAnswer('');
    }
  }, [isOpen, defaultMode]);

  if (!isOpen) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);
    setFieldErrors({});
    setSuccessMessage(null);
    setLoading(true);

    try {
      // Bloqueio de segurança apenas para cadastro de nova conta ou recuperação de senha
      if ((mode === 'register' || mode === 'forgot') && !captcha) {
        setErrorMessage('Aguarde o carregamento do código de segurança antes de prosseguir.');
        setLoading(false);
        return;
      }

      if (mode === 'login') {
        const response = await loginApi({
          email: email.trim(),
          password,
        });
        trackLoginCompleted(response.userId);
        login(response.accessToken, {
          id: response.userId,
          email: response.email,
          fullName: response.fullName,
        });
        setSuccessMessage('Login efetuado com sucesso!');
        setTimeout(() => {
          onClose();
        }, 500);
        return;
      } else if (mode === 'register') {
        const response = await registerApi({
          email: email.trim(),
          fullName: fullName.trim(),
          password,
          captchaToken: captcha?.token,
          captchaAnswer: captchaAnswer.trim(),
        });

        if (response.requiresVerification) {
          setSuccessMessage(
            response.message || 'Código de ativação enviado! Verifique seu e-mail.'
          );
          setMode('verify');
        } else {
          trackSignUpCompleted(response.userId || 'registered_user');
          setSuccessMessage('Conta cadastrada com sucesso!');
          setTimeout(() => {
            onClose();
          }, 600);
        }
      } else if (mode === 'verify') {
        const response = await verifyEmailApi({
          email: email.trim(),
          code: verificationCode.trim(),
        });
        trackSignUpCompleted(response.userId);
        login(response.accessToken, {
          id: response.userId,
          email: response.email,
          fullName: response.fullName,
        });
        setSuccessMessage('Conta verificada e ativada com sucesso!');
        setTimeout(() => {
          onClose();
        }, 800);
      } else if (mode === 'forgot') {
        const res = await forgotPasswordApi({
          email: email.trim(),
          captchaToken: captcha?.token,
          captchaAnswer: captchaAnswer.trim(),
        });
        setSuccessMessage(res.message);
        setMode('reset');
      } else if (mode === 'reset') {
        if (password !== confirmPassword) {
          setErrorMessage('As senhas digitadas não coincidem.');
          setLoading(false);
          return;
        }
        if (password.length < 8) {
          setErrorMessage('A nova senha deve ter no mínimo 8 caracteres.');
          setLoading(false);
          return;
        }

        const res = await resetPasswordApi({
          email: email.trim(),
          code: resetCode.trim(),
          newPassword: password,
        });
        setSuccessMessage(res.message);
        setPassword('');
        setConfirmPassword('');
        setResetCode('');
        setTimeout(() => {
          setMode('login');
        }, 1200);
      }
    } catch (err) {
      if (err instanceof AuthApiException) {
        const msg = err.apiError.message || 'Falha na requisição.';
        setErrorMessage(msg);
        if (err.apiError.details) {
          setFieldErrors(err.apiError.details);
        }

        // Se o e-mail não estiver verificado, redireciona para a tela de ativação
        if (err.apiError.status === 403 || msg.toLowerCase().includes('confirme seu e-mail') || msg.toLowerCase().includes('não verificado')) {
          setMode('verify');
        }

        // Se o erro foi relacionado ao CAPTCHA, renova a imagem automaticamente
        if (msg.toLowerCase().includes('captcha') || msg.toLowerCase().includes('segurança') || msg.toLowerCase().includes('imagem')) {
          loadCaptcha();
        }
      } else {
        setErrorMessage('Não foi possível conectar ao servidor. Verifique sua conexão.');
      }
    } finally {
      setLoading(false);
    }
  };

  const handleResendActivationCode = async () => {
    if (!email) {
      setErrorMessage('Informe o e-mail para receber um novo código.');
      return;
    }
    setResendingCode(true);
    setErrorMessage(null);
    setSuccessMessage(null);
    try {
      const res = await resendVerificationCodeApi({ email: email.trim() });
      setSuccessMessage(res.message || 'Novo código de 6 dígitos enviado com sucesso!');
    } catch (err) {
      if (err instanceof AuthApiException) {
        setErrorMessage(err.apiError.message || 'Não foi possível reenviar o código.');
      } else {
        setErrorMessage('Erro ao solicitar reenvio de código.');
      }
    } finally {
      setResendingCode(false);
    }
  };

  // Renderiza o componente do CAPTCHA visual com imagem assinada pelo servidor
  const renderCaptchaWidget = () => {
    return (
      <div className="p-3 bg-slate-50 border-2 border-slate-200 rounded-2xl space-y-2.5">
        <div className="flex items-center justify-between text-xs font-black text-slate-600">
          <span className="flex items-center gap-1.5">
            <ShieldCheck className="h-4 w-4 text-[#1C4939]" />
            Verificação Anti-Bot
          </span>
          <button
            type="button"
            onClick={() => loadCaptcha(true)}
            disabled={loadingCaptcha}
            className="flex items-center gap-1 text-[11px] font-bold text-slate-500 hover:text-slate-800 transition-colors cursor-pointer disabled:opacity-50"
            title="Trocar imagem"
          >
            <RefreshCw className={`h-3 w-3 ${loadingCaptcha ? 'animate-spin text-[#1C4939]' : ''}`} />
            Trocar
          </button>
        </div>

        <div className="flex items-center gap-2 sm:gap-2.5">
          {/* Imagem do CAPTCHA renderizada diretamente do Base64 (SVG ou PNG) */}
          <div className="relative shrink-0 overflow-hidden rounded-xl border-2 border-slate-200 bg-white shadow-inner flex items-center justify-center min-w-[116px] sm:min-w-[130px] h-[44px]">
            {loadingCaptcha && !captcha ? (
              <span className="text-[11px] font-bold text-slate-400 px-2">Carregando...</span>
            ) : captchaError && !captcha ? (
              <button
                type="button"
                onClick={() => loadCaptcha(true)}
                className="text-[11px] font-bold text-[#1C4939] underline px-2 cursor-pointer"
              >
                Tentar novamente
              </button>
            ) : captcha ? (
              <img
                src={captcha.imageBase64}
                alt="Código de segurança"
                className="w-full h-full object-cover select-none pointer-events-none"
              />
            ) : null}
          </div>

          <input
            type="text"
            required
            maxLength={5}
            disabled={!captcha || loadingCaptcha}
            placeholder={loadingCaptcha && !captcha ? 'Aguarde...' : 'Digite o código'}
            value={captchaAnswer}
            onChange={(e) => setCaptchaAnswer(e.target.value.toUpperCase())}
            className="flex-1 min-w-0 w-full px-3 py-2 bg-white border-2 border-slate-200 rounded-xl text-sm font-black tracking-widest uppercase text-slate-800 placeholder-slate-400 placeholder:normal-case placeholder:font-normal focus:outline-none focus:border-[#1C4939] transition-all disabled:opacity-60"
          />
        </div>
        {captchaError && (
          <p className="text-xs font-bold text-amber-700 mt-0.5">
            Servidor acordando ou sem conexão. Clique em &quot;Trocar&quot; para recarregar o código.
          </p>
        )}
        {fieldErrors.captcha && (
          <p className="text-xs font-bold text-[#EA2B2B] mt-0.5">{fieldErrors.captcha}</p>
        )}
      </div>
    );
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-900/60 backdrop-blur-sm animate-fade-in overflow-y-auto">
      <div
        className="w-full max-w-md rounded-3xl bg-white border-2 border-slate-200 shadow-2xl p-5 sm:p-8 relative max-h-[92vh] overflow-y-auto"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Botão Fechar */}
        <button
          onClick={onClose}
          className="absolute top-5 right-5 p-2 rounded-xl text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors"
          title="Fechar"
        >
          <X className="h-5 w-5 stroke-[2.5]" />
        </button>

        {/* Header e Abas */}
        <div className="text-center space-y-1 mb-5">
          <img
            src="/logo-economia-real.png"
            alt="Economia Real - Logo Oficial"
            width={64}
            height={64}
            loading="lazy"
            className="inline-block h-16 w-16 rounded-3xl object-cover border border-[#1C4939]/40 dark:border-[#D4A94F]/40 shadow-sm mb-2"
          />
          <h2 className="text-2xl font-black tracking-tight text-slate-800">
            {mode === 'login' && 'Entrar na Economia Real'}
            {mode === 'register' && 'Criar Nova Conta'}
            {mode === 'verify' && 'Verificar E-mail'}
            {mode === 'forgot' && 'Recuperar Senha'}
            {mode === 'reset' && 'Criar Nova Senha'}
          </h2>
          <p className="text-xs sm:text-sm font-bold text-slate-500">
            {mode === 'verify' && 'Digite o código de 6 dígitos que enviamos para seu e-mail para ativar sua conta.'}
            {mode === 'forgot' && 'Informe seu e-mail para enviarmos um código de 6 dígitos de recuperação.'}
            {mode === 'reset' && 'Digite o código de 6 dígitos recebido e defina sua nova senha.'}
            {(mode === 'login' || mode === 'register') && 'Economia real, utilizando inteligência artificial para te fazer economizar de verdade'}
          </p>

          {(mode === 'login' || mode === 'register') && (
            <div className="flex bg-slate-100 p-1.5 rounded-2xl mt-4 border-2 border-slate-200/80 gap-1.5">
              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setErrorMessage(null);
                  setFieldErrors({});
                }}
                className={`flex-1 py-2 text-xs sm:text-sm font-black rounded-xl transition-all ${
                  mode === 'login'
                    ? 'bg-[#1C4939] text-white shadow-[0_3px_0_0_#102D25]'
                    : 'text-slate-600 hover:text-slate-800 hover:bg-white/60'
                }`}
              >
                Entrar
              </button>
              <button
                type="button"
                onClick={() => {
                  setMode('register');
                  setErrorMessage(null);
                  setFieldErrors({});
                }}
                className={`flex-1 py-2 text-xs sm:text-sm font-black rounded-xl transition-all ${
                  mode === 'register'
                    ? 'bg-[#1C4939] text-white shadow-[0_3px_0_0_#102D25]'
                    : 'text-slate-600 hover:text-slate-800 hover:bg-white/60'
                }`}
              >
                Cadastrar
              </button>
            </div>
          )}
        </div>

        {/* Feedback de Erro ou Sucesso */}
        {errorMessage && (
          <div className="mb-4 p-3.5 rounded-2xl bg-rose-50 border-2 border-[#FF4B4B] flex items-start gap-2.5 text-xs sm:text-sm font-bold text-[#EA2B2B]">
            <AlertCircle className="h-5 w-5 shrink-0 mt-0.5" />
            <span>{errorMessage}</span>
          </div>
        )}

        {successMessage && (
          <div className="mb-4 p-3.5 rounded-2xl bg-blue-50 border-2 border-[#1C4939] flex items-center gap-2.5 text-xs sm:text-sm font-bold text-[#1C4939]">
            <CheckCircle2 className="h-5 w-5 shrink-0" />
            <span>{successMessage}</span>
          </div>
        )}

        {/* Alerta contextual amigável se o servidor na nuvem estiver acordando de hibernação */}
        {loading && slowServerNotice && (
          <div className="mb-4 p-3.5 rounded-2xl bg-amber-50 border-2 border-amber-300 flex items-center gap-3 text-xs font-bold text-amber-900 animate-fadeIn">
            <span className="h-4 w-4 border-2 border-amber-600 border-t-transparent rounded-full animate-spin shrink-0" />
            <span>O servidor na nuvem está acordando após um tempo inativo... Aguarde só alguns segundos, já vai entrar!</span>
          </div>
        )}

        {/* 1. MODO DE ATIVAÇÃO POR E-MAIL (VERIFY) */}
        {mode === 'verify' && (
          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="p-3.5 rounded-2xl bg-slate-50 border-2 border-slate-200 text-center">
              <p className="text-xs text-slate-500 font-bold mb-0.5">Código de ativação enviado para:</p>
              <p className="text-sm font-black text-slate-800">{email || 'seu e-mail'}</p>
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-black uppercase tracking-wider text-slate-500 text-center">
                Código de 6 Dígitos
              </label>
              <div className="relative">
                <KeyRound className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  required
                  maxLength={6}
                  autoFocus
                  placeholder="000000"
                  value={verificationCode}
                  onChange={(e) => setVerificationCode(e.target.value.replace(/\D/g, ''))}
                  className="w-full text-center tracking-[0.4em] font-mono pl-10 pr-4 py-3 bg-slate-50 border-2 border-slate-200 rounded-2xl text-xl font-black text-slate-800 placeholder-slate-300 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
              </div>
            </div>

            <button
              type="submit"
              disabled={loading || verificationCode.length < 6}
              className="btn-duo btn-duo-green w-full py-3 px-4 text-xs sm:text-sm font-black flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {loading ? (
                <span className="flex items-center gap-2">
                  <span className="h-3.5 w-3.5 border-2 border-white border-t-transparent rounded-full animate-spin" />
                  Validando...
                </span>
              ) : (
                <span className="flex items-center gap-2">
                  Ativar Minha Conta <ArrowRight className="h-4 w-4" />
                </span>
              )}
            </button>

            <div className="flex items-center justify-between pt-2 text-xs">
              <button
                type="button"
                onClick={handleResendActivationCode}
                disabled={resendingCode}
                className="font-bold text-[#1C4939] hover:underline flex items-center gap-1 disabled:opacity-50"
              >
                <Send className="h-3 w-3" />
                {resendingCode ? 'Reenviando...' : 'Reenviar código'}
              </button>

              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setErrorMessage(null);
                  setSuccessMessage(null);
                }}
                className="font-bold text-slate-500 hover:text-slate-800"
              >
                Voltar ao Login
              </button>
            </div>
          </form>
        )}

        {/* 2. MODO ESQUECEU A SENHA (FORGOT) */}
        {mode === 'forgot' && (
          <form onSubmit={handleSubmit} className="space-y-3.5">
            <div className="space-y-1.5">
              <label className="block text-xs font-black uppercase tracking-wider text-slate-500">Seu E-mail Cadastrado</label>
              <div className="relative">
                <Mail className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="email"
                  required
                  autoFocus
                  placeholder="seu.email@exemplo.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="w-full pl-10 pr-3.5 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-sm font-bold text-slate-800 placeholder-slate-400 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
              </div>
            </div>

            {renderCaptchaWidget()}

            <button
              type="submit"
              disabled={loading}
              className="btn-duo btn-duo-green w-full mt-2 py-3 px-4 text-xs sm:text-sm font-black flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {loading ? (
                <span className="flex items-center gap-2">
                  <span className="h-3.5 w-3.5 border-2 border-white border-t-transparent rounded-full animate-spin" />
                  Enviando...
                </span>
              ) : (
                'Enviar Código de Recuperação'
              )}
            </button>

            <div className="text-center pt-2 text-xs">
              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setErrorMessage(null);
                  setSuccessMessage(null);
                }}
                className="font-bold text-slate-500 hover:text-slate-800"
              >
                Lembrou da senha? Voltar ao Login
              </button>
            </div>
          </form>
        )}

        {/* 3. MODO REDEFINIR SENHA (RESET) */}
        {mode === 'reset' && (
          <form onSubmit={handleSubmit} className="space-y-3.5">
            <div className="p-3 rounded-2xl bg-blue-50/70 border border-blue-200 text-center">
              <p className="text-xs text-blue-700 font-bold">Código enviado para: <strong className="text-slate-800">{email}</strong></p>
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-black uppercase tracking-wider text-slate-500 text-center">
                Código de 6 Dígitos
              </label>
              <div className="relative">
                <Key className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  required
                  maxLength={6}
                  autoFocus
                  placeholder="000000"
                  value={resetCode}
                  onChange={(e) => setResetCode(e.target.value.replace(/\D/g, ''))}
                  className="w-full text-center tracking-[0.3em] font-mono pl-10 pr-4 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-lg font-black text-slate-800 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-black uppercase tracking-wider text-slate-500">Nova Senha</label>
              <div className="relative">
                <Lock className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  placeholder="Mínimo 8 caracteres"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="w-full pl-10 pr-10 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-sm font-bold text-slate-800 placeholder-slate-400 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  className="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <div className="space-y-1.5">
              <label className="block text-xs font-black uppercase tracking-wider text-slate-500">Confirmar Nova Senha</label>
              <div className="relative">
                <Lock className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type={showConfirmPassword ? 'text' : 'password'}
                  required
                  placeholder="Repita a nova senha"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  className="w-full pl-10 pr-10 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-sm font-bold text-slate-800 placeholder-slate-400 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
                <button
                  type="button"
                  onClick={() => setShowConfirmPassword(!showConfirmPassword)}
                  className="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  {showConfirmPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={loading || resetCode.length < 6 || password.length < 8}
              className="btn-duo btn-duo-green w-full mt-2 py-3 px-4 text-xs sm:text-sm font-black flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {loading ? (
                <span className="flex items-center gap-2">
                  <span className="h-3.5 w-3.5 border-2 border-white border-t-transparent rounded-full animate-spin" />
                  Salvando...
                </span>
              ) : (
                'Salvar Nova Senha'
              )}
            </button>

            <div className="text-center pt-2 text-xs">
              <button
                type="button"
                onClick={() => {
                  setMode('login');
                  setErrorMessage(null);
                  setSuccessMessage(null);
                }}
                className="font-bold text-slate-500 hover:text-slate-800"
              >
                Voltar ao Login
              </button>
            </div>
          </form>
        )}

        {/* 4. MODO LOGIN OU CADASTRO */}
        {(mode === 'login' || mode === 'register') && (
          <form onSubmit={handleSubmit} className="space-y-3.5">
            {mode === 'register' && (
              <div className="space-y-1.5">
                <label className="block text-xs font-black uppercase tracking-wider text-slate-500">Nome Completo</label>
                <div className="relative">
                  <User className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    required
                    placeholder="Ex: Pedro Silva"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    className="w-full pl-10 pr-3.5 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-sm font-bold text-slate-800 placeholder-slate-400 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                  />
                </div>
                {fieldErrors.fullName && (
                  <p className="text-xs font-bold text-[#EA2B2B] mt-0.5">{fieldErrors.fullName}</p>
                )}
              </div>
            )}

            <div className="space-y-1.5">
              <label className="block text-xs font-black uppercase tracking-wider text-slate-500">E-mail</label>
              <div className="relative">
                <Mail className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="email"
                  required
                  placeholder="seu.email@exemplo.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="w-full pl-10 pr-3.5 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-sm font-bold text-slate-800 placeholder-slate-400 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
              </div>
              {fieldErrors.email && (
                <p className="text-xs font-bold text-[#EA2B2B] mt-0.5">{fieldErrors.email}</p>
              )}
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <label className="block text-xs font-black uppercase tracking-wider text-slate-500">Senha</label>
                {mode === 'login' && (
                  <button
                    type="button"
                    onClick={() => {
                      setMode('forgot');
                      setErrorMessage(null);
                      setSuccessMessage(null);
                    }}
                    className="text-xs font-bold text-[#1C4939] hover:underline"
                  >
                    Esqueceu a senha?
                  </button>
                )}
              </div>
              <div className="relative">
                <Lock className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  placeholder="Mínimo de 8 caracteres"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="w-full pl-10 pr-10 py-2.5 bg-slate-50 border-2 border-slate-200 rounded-2xl text-sm font-bold text-slate-800 placeholder-slate-400 focus:outline-none focus:border-[#1C4939] focus:bg-white transition-all"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  className="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              {fieldErrors.password && (
                <p className="text-xs font-bold text-[#EA2B2B] mt-0.5">{fieldErrors.password}</p>
              )}
            </div>

            {/* WIDGET DE CAPTCHA VISUAL - Exclusivo para cadastro de novos usuários contra robôs */}
            {mode === 'register' && renderCaptchaWidget()}

            <button
              type="submit"
              disabled={loading}
              className="btn-duo btn-duo-green w-full mt-2 py-3 px-4 text-xs sm:text-sm font-black flex items-center justify-center gap-2 disabled:opacity-50"
            >
              {loading ? (
                <span className="flex items-center gap-2">
                  <span className="h-3.5 w-3.5 border-2 border-white border-t-transparent rounded-full animate-spin" />
                  Processando...
                </span>
              ) : mode === 'login' ? (
                'Entrar na Plataforma'
              ) : (
                'Criar Minha Conta'
              )}
            </button>
          </form>
        )}
      </div>
    </div>
  );
};
