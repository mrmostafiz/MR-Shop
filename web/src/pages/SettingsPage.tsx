import { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Cloud,
  DatabaseBackup,
  FileSpreadsheet,
  Fingerprint,
  HelpCircle,
  ImagePlus,
  KeyRound,
  Lock,
  LogOut,
  Pencil,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  Store,
  Trash2,
  UserCheck,
  UserPlus,
  Users,
} from 'lucide-react';
import { StaffAndDeviceManager } from '../components/StaffAndDeviceManager';
import { clearWebAiConfig, getWebAiConfig, saveWebAiConfig } from '../ai/businessAi';
import { pingAppsScript } from '../sync/appsScript';
import { shopCodeForOwner } from '../sync/cloudAccessHelpers';
import {
  decryptAndroidBackupEnvelope,
  exportStateAsJson,
  parsePlainBackupJson,
} from '../utils/backup';
import { isPlatformBiometricSupported } from '../utils/biometricWeb';
import { isValidPinFormat } from '../utils/passwordHash';
import {
  defaultPermissionsForRole,
  deserializePermissions,
  EDITABLE_STAFF_PERMISSIONS,
  getEffectivePermissions,
  hasPermission,
  permissionTitle,
} from '../utils/rolePermissions';
import { formatDateTime, type WebStrings } from '../i18n/strings';
import type {
  AccountRole,
  AppPermissionKey,
  DeviceRegistrationCloud,
  LanguageCode,
  ShopAccessInviteCloud,
  ShopAccount,
  ShopSettings,
  ShopState,
} from '../types';

const LOGO_MAX_CHARS = 22000;

async function compressShopLogoFile(file: File): Promise<string> {
  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error('Failed to load logo image'));
      el.src = objectUrl;
    });
    const w = Math.max(1, img.naturalWidth || img.width);
    const h = Math.max(1, img.naturalHeight || img.height);
    const dims = [280, 220, 160];
    let lastUrl = '';

    for (const maxDim of dims) {
      const ratio = Math.min(1, maxDim / Math.max(w, h));
      const dw = Math.max(1, Math.round(w * ratio));
      const dh = Math.max(1, Math.round(h * ratio));
      const canvas = document.createElement('canvas');
      canvas.width = dw;
      canvas.height = dh;
      const ctx = canvas.getContext('2d');
      if (!ctx) break;
      ctx.clearRect(0, 0, dw, dh);
      ctx.drawImage(img, 0, 0, dw, dh);
      const pngUrl = canvas.toDataURL('image/png');
      if (pngUrl.length <= LOGO_MAX_CHARS) return pngUrl;

      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, dw, dh);
      ctx.drawImage(img, 0, 0, dw, dh);
      for (const q of [0.8, 0.65, 0.48, 0.34]) {
        lastUrl = canvas.toDataURL('image/jpeg', q);
        if (lastUrl.length <= LOGO_MAX_CHARS) return lastUrl;
      }
    }
    return lastUrl;
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

interface Props {
  state: ShopState;
  t: WebStrings;
  firebaseUser: User | null;
  currentAccount: ShopAccount | null;
  pendingCount: number;
  syncing: boolean;
  syncNotice: string;
  isOwnerSession: boolean;
  effectiveOwnerUid: string;
  ownerStaffInvites: ShopAccessInviteCloud[];
  ownerDevices: DeviceRegistrationCloud[];
  accessActionLoading: boolean;
  onConnectCloudGoogle: () => Promise<void>;
  onOpenShopSetupModal: () => void;
  onSignOutCloud: () => Promise<void>;
  onDisconnectAdminShop: () => Promise<void>;
  onInviteOrApproveStaff: (params: {
    staffEmail: string;
    staffName: string;
    role: 'MANAGER' | 'SALES_STAFF';
    permissions: AppPermissionKey[];
    status?: string;
  }) => Promise<{ ok: boolean; error?: string }>;
  onRemoveStaffAccess: (invite: ShopAccessInviteCloud) => Promise<void>;
  onUpdateDeviceStatus: (deviceId: string, status: string) => Promise<void>;
  onRenameDevice: (deviceId: string, newName: string) => Promise<void>;
  onRemoveDevice: (deviceId: string) => Promise<void>;
  onUpdateSettings: (patch: Partial<ShopSettings>) => void;
  onSaveShopProfile: (patch: {
    shopName?: string;
    shopPhone?: string;
    shopAddress?: string;
    shopLogoData?: string;
    facebookPageUrl?: string;
    invoiceLanguage?: LanguageCode;
  }) => void;
  onUpdateThresholdSettings: (params: {
    defaultThreshold: number;
    useGlobalThreshold: boolean;
    notifyLowStock: boolean;
    applyToAllProducts: boolean;
  }) => void;
  onSyncAll: () => void;
  onPullCloud: () => void;
  onRestoreState: (incoming: Partial<ShopState>) => void;
  onLockNow: () => void;
  onLogoutAccount: () => void;
  onChangeOwnPin: (
    currentPin: string,
    newPin: string,
    skipCurrentVerify?: boolean
  ) => Promise<{ ok: boolean; error?: string }>;
  onVerifyGmailForForgotPin: (expectedEmail?: string) => Promise<{
    ok: boolean;
    verifiedEmail?: string;
    error?: string;
  }>;
  onResetPinAfterGmailVerify: (
    newPin: string,
    verifiedEmail?: string
  ) => Promise<{ ok: boolean; error?: string }>;
  onRegisterBiometric: () => Promise<{ ok: boolean; error?: string }>;
  onToggleBiometricLock: (enabled: boolean) => Promise<{ ok: boolean; error?: string }>;
  onUpdateStaffPinDirect: (params: {
    invite: ShopAccessInviteCloud;
    newPin: string;
  }) => Promise<{ ok: boolean; error?: string }>;
  onChangeStaffGmailDirect: (params: {
    oldInvite: ShopAccessInviteCloud;
    newStaffEmail: string;
    staffName: string;
    role: 'MANAGER' | 'SALES_STAFF';
    permissions: AppPermissionKey[];
    status?: string;
    newPin?: string;
  }) => Promise<{ ok: boolean; error?: string }>;
  onSaveStaffAccount: (input: {
    uuid?: string;
    username: string;
    fullName: string;
    role: AccountRole;
    permissions?: AppPermissionKey[];
    password?: string;
    pin?: string;
    isActive: boolean;
  }) => Promise<{ ok: boolean; error?: string }>;
  onDeleteStaffAccount: (uuid: string) => { ok: boolean; error?: string };
}

export function SettingsPage({
  state,
  t,
  firebaseUser,
  currentAccount,
  pendingCount,
  syncing,
  syncNotice,
  isOwnerSession,
  effectiveOwnerUid,
  ownerStaffInvites,
  ownerDevices,
  accessActionLoading,
  onConnectCloudGoogle,
  onOpenShopSetupModal,
  onSignOutCloud,
  onDisconnectAdminShop,
  onInviteOrApproveStaff,
  onRemoveStaffAccess,
  onUpdateDeviceStatus,
  onRenameDevice,
  onRemoveDevice,
  onUpdateSettings,
  onSaveShopProfile,
  onUpdateThresholdSettings,
  onSyncAll,
  onPullCloud,
  onRestoreState,
  onLockNow,
  onLogoutAccount,
  onChangeOwnPin,
  onVerifyGmailForForgotPin,
  onResetPinAfterGmailVerify,
  onRegisterBiometric,
  onToggleBiometricLock,
  onUpdateStaffPinDirect,
  onChangeStaffGmailDirect,
  onSaveStaffAccount,
  onDeleteStaffAccount,
}: Props) {
  const canManageUsers = hasPermission(currentAccount, 'MANAGE_USERS');
  const canChangeSettings = hasPermission(currentAccount, 'CHANGE_SETTINGS');
  const canConfigureSheets = hasPermission(currentAccount, 'CONFIGURE_SHEETS');
  const canBackupRestore = hasPermission(currentAccount, 'BACKUP_RESTORE');
  const [shopName, setShopName] = useState(state.settings.shopName);
  const [shopPhone, setShopPhone] = useState(state.settings.shopPhone);
  const [shopAddress, setShopAddress] = useState(state.settings.shopAddress);
  const [shopLogoData, setShopLogoData] = useState(state.settings.shopLogoData);
  const [facebookPageUrl, setFacebookPageUrl] = useState(state.settings.facebookPageUrl);
  const [profileSavedMsg, setProfileSavedMsg] = useState('');
  const [appsScriptUrl, setAppsScriptUrl] = useState(state.settings.appsScriptUrl);
  const [spreadsheetId, setSpreadsheetId] = useState(state.settings.spreadsheetId);
  const [pingMessage, setPingMessage] = useState('');
  const [backupMessage, setBackupMessage] = useState('');
  const [recoveryKey, setRecoveryKey] = useState('');
  const [newPin, setNewPin] = useState('');
  const [lockPinError, setLockPinError] = useState('');
  const [authError, setAuthError] = useState('');
  const [authLoading, setAuthLoading] = useState(false);
  const [minThreshold, setMinThreshold] = useState(
    String(Math.max(1, state.settings.defaultMinStockThreshold || 5))
  );
  const [useGlobalThreshold, setUseGlobalThreshold] = useState(
    Boolean(state.settings.useGlobalMinStockThreshold)
  );
  const [notifyLowStock, setNotifyLowStock] = useState(state.settings.notifyLowStock !== false);
  const [thresholdSavedMsg, setThresholdSavedMsg] = useState('');
  const [aiGeminiKey, setAiGeminiKey] = useState(() => getWebAiConfig().geminiApiKey);
  const [aiDebugToken, setAiDebugToken] = useState(() => getWebAiConfig().appCheckDebugToken);
  const [aiSiteKey, setAiSiteKey] = useState(() => getWebAiConfig().recaptchaSiteKey);
  const [aiSavedMsg, setAiSavedMsg] = useState('');

  // Account PIN (6-8 digits), Gmail reset, & Biometric state
  const [curPin, setCurPin] = useState('');
  const [nextOwnPin, setNextOwnPin] = useState('');
  const [confirmOwnPin, setConfirmOwnPin] = useState('');
  const [pinMsg, setPinMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [forgotVerifiedEmail, setForgotVerifiedEmail] = useState('');
  const [forgotVerifying, setForgotVerifying] = useState(false);
  const [bioSupported, setBioSupported] = useState(false);
  const [bioMsg, setBioMsg] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => {
    let active = true;
    void isPlatformBiometricSupported().then((ok) => {
      if (active) setBioSupported(ok);
    });
    return () => {
      active = false;
    };
  }, []);

  // Staff Account Form state (Admin only)
  const [staffEditorOpen, setStaffEditorOpen] = useState(false);
  const [editingStaffUuid, setEditingStaffUuid] = useState<string | undefined>(undefined);
  const [staffUsername, setStaffUsername] = useState('');
  const [staffFullName, setStaffFullName] = useState('');
  const [staffRole, setStaffRole] = useState<AccountRole>('CASHIER');
  const [staffPermissions, setStaffPermissions] = useState<AppPermissionKey[]>(() =>
    defaultPermissionsForRole('CASHIER')
  );
  const [staffPassword, setStaffPassword] = useState('');
  const [staffPin, setStaffPin] = useState('');
  const [staffActive, setStaffActive] = useState(true);
  const [staffMsg, setStaffMsg] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => {
    setShopName(state.settings.shopName);
    setShopPhone(state.settings.shopPhone);
    setShopAddress(state.settings.shopAddress);
    setShopLogoData(state.settings.shopLogoData);
    setFacebookPageUrl(state.settings.facebookPageUrl);
    setAppsScriptUrl(state.settings.appsScriptUrl);
    setSpreadsheetId(state.settings.spreadsheetId);
    setMinThreshold(String(Math.max(1, state.settings.defaultMinStockThreshold || 5)));
    setUseGlobalThreshold(Boolean(state.settings.useGlobalMinStockThreshold));
    setNotifyLowStock(state.settings.notifyLowStock !== false);
  }, [
    state.settings.shopName,
    state.settings.shopPhone,
    state.settings.shopAddress,
    state.settings.shopLogoData,
    state.settings.facebookPageUrl,
    state.settings.appsScriptUrl,
    state.settings.spreadsheetId,
    state.settings.defaultMinStockThreshold,
    state.settings.useGlobalMinStockThreshold,
    state.settings.notifyLowStock,
  ]);

  async function handleGoogleLogin() {
    setAuthError('');
    setAuthLoading(true);
    try {
      await onConnectCloudGoogle();
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Google Sign-In failed');
    } finally {
      setAuthLoading(false);
    }
  }

  async function handleTestSheets() {
    onUpdateSettings({ appsScriptUrl: appsScriptUrl.trim(), spreadsheetId: spreadsheetId.trim() });
    setPingMessage('Testing...');
    const res = await pingAppsScript(appsScriptUrl.trim(), spreadsheetId.trim());
    setPingMessage(res.success ? `Connected: ${res.spreadsheetName || res.message}` : `Error: ${res.message}`);
  }

  async function handleRestorePlainFile(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      const restored = parsePlainBackupJson(text);
      onRestoreState(restored);
      setBackupMessage(`Restored backup from ${file.name}`);
    } catch (err) {
      setBackupMessage(err instanceof Error ? err.message : 'Invalid JSON backup');
    }
    e.target.value = '';
  }

  async function handleRestoreEncryptedAndroid(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      if (!recoveryKey.trim()) {
        setBackupMessage('Enter MRSHOP_KEY_V1 recovery key first.');
        return;
      }
      const restored = await decryptAndroidBackupEnvelope(text, recoveryKey);
      onRestoreState(restored);
      setBackupMessage(`Decrypted & restored Android backup (${file.name})`);
    } catch (err) {
      setBackupMessage(err instanceof Error ? err.message : 'Decryption failed');
    }
    e.target.value = '';
  }

  async function handleSetPin(e: React.FormEvent) {
    e.preventDefault();
    const cleaned = newPin.trim();
    if (!isValidPinFormat(cleaned)) {
      setLockPinError(t.pinFormatError);
      return;
    }
    setLockPinError('');
    const res = await onChangeOwnPin('', cleaned, true);
    if (!res.ok) {
      setLockPinError(res.error === 'INVALID_PIN_FORMAT' ? t.pinFormatError : res.error || t.pinFormatError);
      return;
    }
    setNewPin('');
  }

  function roleLabel(role: AccountRole): string {
    if (role === 'ADMINISTRATOR') return t.roleAdminLabel;
    if (role === 'MANAGER') return t.roleManagerLabel;
    return t.roleCashierLabel;
  }

  async function handleChangeOwnPinSubmit(e: React.FormEvent) {
    e.preventDefault();
    setPinMsg(null);
    const p1 = nextOwnPin.trim();
    const p2 = confirmOwnPin.trim();
    if (!isValidPinFormat(p1)) {
      setPinMsg({ ok: false, text: t.pinFormatError });
      return;
    }
    if (p1 !== p2) {
      setPinMsg({ ok: false, text: t.pinMismatchError });
      return;
    }

    const res = forgotVerifiedEmail
      ? await onResetPinAfterGmailVerify(p1, forgotVerifiedEmail)
      : await onChangeOwnPin(curPin.trim(), p1, !currentAccount?.pinHash);

    if (!res.ok) {
      const msg =
        res.error === 'INVALID_CURRENT_PIN'
          ? t.invalidCredentialsMsg
          : res.error === 'INVALID_PIN_FORMAT'
            ? t.pinFormatError
            : res.error === 'NO_MATCHING_GMAIL_ACCOUNT'
              ? t.noMatchingGmailPinResetMsg
              : res.error || t.invalidCredentialsMsg;
      setPinMsg({ ok: false, text: msg });
      return;
    }
    setCurPin('');
    setNextOwnPin('');
    setConfirmOwnPin('');
    setForgotVerifiedEmail('');
    setPinMsg({ ok: true, text: t.pinUpdatedSuccessMsg });
  }

  async function handleVerifyForgotPinSettings() {
    setPinMsg(null);
    setForgotVerifying(true);
    try {
      const expectedEmail =
        currentAccount?.email ||
        (currentAccount?.role === 'ADMINISTRATOR'
          ? state.settings.shopOwnerEmail || state.settings.firebaseConnectedEmail
          : undefined);
      const res = await onVerifyGmailForForgotPin(expectedEmail);
      if (!res.ok || !res.verifiedEmail) {
        setPinMsg({ ok: false, text: res.error || t.googleLoginFailedMsg });
        return;
      }
      setForgotVerifiedEmail(res.verifiedEmail);
    } finally {
      setForgotVerifying(false);
    }
  }

  function openNewStaffEditor() {
    setEditingStaffUuid(undefined);
    setStaffUsername('');
    setStaffFullName('');
    setStaffRole('CASHIER');
    setStaffPermissions(defaultPermissionsForRole('CASHIER'));
    setStaffPassword('');
    setStaffPin('');
    setStaffActive(true);
    setStaffMsg(null);
    setStaffEditorOpen(true);
  }

  function openEditStaffEditor(acc: ShopAccount) {
    setEditingStaffUuid(acc.uuid);
    setStaffUsername(acc.username);
    setStaffFullName(acc.fullName);
    setStaffRole(acc.role);
    setStaffPermissions(deserializePermissions(acc.permissions, acc.role));
    setStaffPassword('');
    setStaffPin('');
    setStaffActive(acc.isActive);
    setStaffMsg(null);
    setStaffEditorOpen(true);
  }

  function toggleStaffPermission(perm: AppPermissionKey) {
    setStaffPermissions((prev) =>
      prev.includes(perm) ? prev.filter((x) => x !== perm) : [...prev, perm]
    );
  }

  async function handleSaveStaff(e: React.FormEvent) {
    e.preventDefault();
    setStaffMsg(null);
    const res = await onSaveStaffAccount({
      uuid: editingStaffUuid,
      username: staffUsername,
      fullName: staffFullName,
      role: staffRole,
      permissions:
        staffRole === 'ADMINISTRATOR'
          ? defaultPermissionsForRole('ADMINISTRATOR')
          : staffPermissions.length > 0
            ? staffPermissions
            : defaultPermissionsForRole(staffRole),
      password: staffPassword,
      pin: staffPin,
      isActive: staffActive,
    });
    if (!res.ok) {
      const errMap: Record<string, string> = {
        USERNAME_REQUIRED: t.usernameRequiredMsg,
        USERNAME_TAKEN: t.usernameTakenMsg,
        PASSWORD_TOO_SHORT: t.passwordTooShortMsg,
        INVALID_PIN_FORMAT: t.pinFormatError,
        CANNOT_DISABLE_SELF: t.cannotDeleteSelfMsg,
      };
      setStaffMsg({ ok: false, text: errMap[res.error ?? ''] || res.error || 'Error' });
      return;
    }
    setStaffEditorOpen(false);
    setStaffMsg({ ok: true, text: t.staffSavedMsg });
  }

  return (
    <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
      {/* Account & Security (Web & PC Login) */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-4 text-xs lg:col-span-2">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-gray-100 pb-3">
          <div className="flex items-center gap-2">
            <UserCheck className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.accountSecurityTitle}</h2>
          </div>
          {currentAccount && (
            <button
              type="button"
              onClick={onLogoutAccount}
              className="inline-flex items-center gap-1.5 rounded-xl bg-red-50 px-3.5 py-2 font-bold text-[#E02424] hover:bg-red-100"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>{t.logoutAccountLabel}</span>
            </button>
          )}
        </div>

        <div className={`grid grid-cols-1 gap-5 ${canManageUsers ? 'lg:grid-cols-2' : ''}`}>
          {/* Active account & Change Password */}
          <div className="space-y-3">
            {currentAccount && (
              <div className="flex items-center justify-between rounded-xl bg-blue-50/70 px-3.5 py-3">
                <div>
                  <p className="text-[11px] font-semibold text-gray-500">{t.signedInAsLabel}</p>
                  <p className="text-sm font-extrabold text-[#0D2B5C]">
                    {currentAccount.fullName}{' '}
                    <span className="font-mono-num text-xs font-semibold text-[#1565C0]">
                      @{currentAccount.username}
                    </span>
                  </p>
                </div>
                <span className="rounded-full bg-[#1565C0] px-2.5 py-1 text-[10px] font-extrabold text-white">
                  {roleLabel(currentAccount.role)}
                </span>
              </div>
            )}

            <form
              onSubmit={(e) => void handleChangeOwnPinSubmit(e)}
              className="space-y-2.5 rounded-xl border border-gray-100 bg-gray-50/50 p-3.5"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
                  <KeyRound className="h-4 w-4 text-[#1565C0]" />
                  <span>{t.changePinSectionTitle}</span>
                </div>
                {currentAccount?.pinHash && !forgotVerifiedEmail && (
                  <button
                    type="button"
                    disabled={forgotVerifying}
                    onClick={() => void handleVerifyForgotPinSettings()}
                    className="inline-flex items-center gap-1 text-[11px] font-bold text-[#1565C0] hover:underline disabled:opacity-50"
                  >
                    <HelpCircle className="h-3.5 w-3.5" />
                    <span>{forgotVerifying ? '...' : t.forgotPinBtn}</span>
                  </button>
                )}
              </div>

              {forgotVerifiedEmail ? (
                <p className="rounded-xl bg-emerald-50 px-3 py-1.5 font-bold text-emerald-800">
                  Gmail Verified: {forgotVerifiedEmail}
                </p>
              ) : (
                Boolean(currentAccount?.pinHash) && (
                  <input
                    type="password"
                    inputMode="numeric"
                    required
                    minLength={4}
                    maxLength={8}
                    placeholder={t.currentPinLabel}
                    value={curPin}
                    onChange={(e) => setCurPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                    className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 font-mono-num"
                  />
                )
              )}

              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                <input
                  type="password"
                  inputMode="numeric"
                  required
                  minLength={6}
                  maxLength={8}
                  placeholder={t.newPinLabel}
                  value={nextOwnPin}
                  onChange={(e) => setNextOwnPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                  className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 font-mono-num"
                />
                <input
                  type="password"
                  inputMode="numeric"
                  required
                  minLength={6}
                  maxLength={8}
                  placeholder={t.confirmPinLabel}
                  value={confirmOwnPin}
                  onChange={(e) => setConfirmOwnPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                  className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 font-mono-num"
                />
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="submit"
                  className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white hover:bg-[#0D2B5C]"
                >
                  {t.updatePinBtn}
                </button>
                {pinMsg && (
                  <span
                    className={`font-semibold ${
                      pinMsg.ok ? 'text-emerald-700' : 'text-[#E02424]'
                    }`}
                  >
                    {pinMsg.text}
                  </span>
                )}
              </div>
            </form>

            {/* WebAuthn Biometric / Windows Hello Unlock */}
            <div className="rounded-xl border border-blue-100 bg-blue-50/40 p-3.5 space-y-2.5">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
                  <Fingerprint className="h-4 w-4 text-[#1565C0]" />
                  <span>{t.biometricSettingsTitle}</span>
                </div>
                {currentAccount?.biometricCredentialId && state.settings.biometricLoginEnabled && (
                  <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[10px] font-extrabold text-emerald-800">
                    {t.biometricEnrolledBadge}
                  </span>
                )}
              </div>

              {bioSupported ? (
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-semibold text-gray-700">
                    <input
                      type="checkbox"
                      checked={Boolean(state.settings.biometricLoginEnabled)}
                      onChange={async (e) => {
                        setBioMsg(null);
                        const res = await onToggleBiometricLock(e.target.checked);
                        if (!res.ok) {
                          setBioMsg({ ok: false, text: res.error || 'Biometric setup failed' });
                        }
                      }}
                      className="h-4 w-4 rounded accent-[#1565C0]"
                    />
                    <span>{t.enableBiometricOnLoginLabel}</span>
                  </label>

                  <button
                    type="button"
                    onClick={async () => {
                      setBioMsg(null);
                      const res = await onRegisterBiometric();
                      setBioMsg(
                        res.ok
                          ? { ok: true, text: t.biometricEnrolledBadge }
                          : { ok: false, text: res.error || 'Failed' }
                      );
                    }}
                    className="rounded-xl bg-[#0D2B5C] px-3 py-1.5 text-xs font-bold text-white hover:bg-[#1565C0]"
                  >
                    {t.biometricEnrollBtn}
                  </button>
                </div>
              ) : (
                <p className="text-[11px] text-gray-500">
                  {state.settings.language === 'bn'
                    ? 'এই ব্রাউজার বা ডিভাইসে WebAuthn বায়োমেট্রিক পাওয়া যায়নি (সিকিউর কনটেক্সট প্রয়োজন)।'
                    : 'Platform biometric / Windows Hello hardware is not available in this browser context.'}
                </p>
              )}

              {bioMsg && (
                <p
                  className={`text-[11px] font-bold ${
                    bioMsg.ok ? 'text-emerald-700' : 'text-[#E02424]'
                  }`}
                >
                  {bioMsg.text}
                </p>
              )}
            </div>
          </div>

          {/* Local Staff Accounts (Users with MANAGE_USERS) */}
          {canManageUsers && (
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
                  <Users className="h-4 w-4 text-[#1565C0]" />
                  <span>{t.staffAccountsTitle}</span>
                </div>
                <button
                  type="button"
                  onClick={openNewStaffEditor}
                  className="inline-flex items-center gap-1 rounded-xl bg-[#FFC400] px-3 py-1.5 font-extrabold text-[#0D2B5C] hover:bg-[#E5AE00]"
                >
                  <UserPlus className="h-3.5 w-3.5" />
                  <span>{t.addStaffAccountLabel}</span>
                </button>
              </div>

              <div className="space-y-2 max-h-56 overflow-y-auto pr-1">
                {(state.accounts ?? []).map((acc) => {
                  const isSelf = acc.uuid === currentAccount?.uuid;
                  return (
                    <div
                      key={acc.uuid}
                      className="flex items-center justify-between gap-2 rounded-xl border border-gray-200 bg-white px-3 py-2.5"
                    >
                      <div className="min-w-0">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="truncate font-bold text-[#0D2B5C]">{acc.fullName}</span>
                          <span className="font-mono-num text-[11px] text-gray-500">
                            @{acc.username}
                          </span>
                          <span className="rounded-md bg-blue-50 px-1.5 py-0.5 text-[10px] font-bold text-[#1565C0]">
                            {roleLabel(acc.role)}
                          </span>
                          <span
                            className={`rounded-md px-1.5 py-0.5 text-[10px] font-bold ${
                              acc.isActive
                                ? 'bg-emerald-50 text-emerald-700'
                                : 'bg-red-50 text-red-700'
                            }`}
                          >
                            {acc.isActive ? t.activeStatusLabel : t.disabledStatusLabel}
                          </span>
                        </div>
                      </div>
                      <div className="flex shrink-0 items-center gap-1">
                        <button
                          type="button"
                          onClick={() => openEditStaffEditor(acc)}
                          className="rounded-lg bg-gray-100 p-1.5 text-gray-700 hover:bg-blue-50 hover:text-[#1565C0]"
                          title={t.edit}
                        >
                          <Pencil className="h-3.5 w-3.5" />
                        </button>
                        {!isSelf && (
                          <button
                            type="button"
                            onClick={() => onDeleteStaffAccount(acc.uuid)}
                            className="rounded-lg bg-red-50 p-1.5 text-red-600 hover:bg-red-100"
                            title={t.delete}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>

              {staffMsg && !staffEditorOpen && (
                <p
                  className={`rounded-lg px-3 py-1.5 font-semibold ${
                    staffMsg.ok ? 'bg-emerald-50 text-emerald-800' : 'bg-red-50 text-red-700'
                  }`}
                >
                  {staffMsg.text}
                </p>
              )}

              {staffEditorOpen && (
                <form
                  onSubmit={handleSaveStaff}
                  className="space-y-2.5 rounded-xl border border-blue-200 bg-blue-50/40 p-3.5"
                >
                  <p className="font-extrabold text-[#0D2B5C]">
                    {editingStaffUuid ? t.editStaffAccountLabel : t.addStaffAccountLabel}
                  </p>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                    <input
                      required
                      placeholder={t.usernameLabel}
                      value={staffUsername}
                      onChange={(e) => setStaffUsername(e.target.value)}
                      className="rounded-xl border border-gray-300 bg-white px-3 py-2"
                    />
                    <input
                      required
                      placeholder={t.fullNameLabel}
                      value={staffFullName}
                      onChange={(e) => setStaffFullName(e.target.value)}
                      className="rounded-xl border border-gray-300 bg-white px-3 py-2"
                    />
                  </div>
                  <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                    <select
                      value={staffRole}
                      onChange={(e) => {
                        const r = e.target.value as AccountRole;
                        setStaffRole(r);
                        setStaffPermissions(defaultPermissionsForRole(r));
                      }}
                      className="rounded-xl border border-gray-300 bg-white px-3 py-2"
                    >
                      <option value="ADMINISTRATOR">{t.roleAdminLabel}</option>
                      <option value="MANAGER">{t.roleManagerLabel}</option>
                      <option value="CASHIER">{t.roleCashierLabel}</option>
                    </select>
                    <input
                      type="password"
                      required={!editingStaffUuid}
                      placeholder={
                        editingStaffUuid ? `${t.passwordLabel} (blank = keep)` : t.newPasswordLabel
                      }
                      value={staffPassword}
                      onChange={(e) => setStaffPassword(e.target.value)}
                      className="rounded-xl border border-gray-300 bg-white px-3 py-2"
                    />
                    <input
                      type="password"
                      inputMode="numeric"
                      minLength={staffPin.trim() ? 6 : undefined}
                      maxLength={8}
                      placeholder={t.optionalPinLabel}
                      value={staffPin}
                      onChange={(e) => setStaffPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                      className="rounded-xl border border-gray-300 bg-white px-3 py-2 font-mono-num"
                    />
                  </div>
                  {staffRole !== 'ADMINISTRATOR' && (
                    <div className="space-y-1">
                      <p className="text-[11px] font-bold text-gray-700">
                        {t.cloudPermissionsLabel}
                      </p>
                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
                        {EDITABLE_STAFF_PERMISSIONS.map((perm) => (
                          <label
                            key={perm}
                            className="flex cursor-pointer items-center gap-1.5 rounded-lg border border-gray-200 bg-white px-2 py-1 text-[11px] text-[#0D2B5C]"
                          >
                            <input
                              type="checkbox"
                              checked={staffPermissions.includes(perm)}
                              onChange={() => toggleStaffPermission(perm)}
                              className="h-3.5 w-3.5 accent-[#1565C0]"
                            />
                            <span>{permissionTitle(perm, state.settings.language)}</span>
                          </label>
                        ))}
                      </div>
                    </div>
                  )}
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <label className="inline-flex cursor-pointer items-center gap-2 font-semibold text-gray-700">
                      <input
                        type="checkbox"
                        checked={staffActive}
                        onChange={(e) => setStaffActive(e.target.checked)}
                        className="h-4 w-4 accent-[#1565C0]"
                      />
                      <span>{t.activeStatusLabel}</span>
                    </label>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => setStaffEditorOpen(false)}
                        className="rounded-xl border border-gray-300 bg-white px-3 py-1.5 font-bold text-gray-700"
                      >
                        {t.cancel}
                      </button>
                      <button
                        type="submit"
                        className="rounded-xl bg-[#1565C0] px-4 py-1.5 font-bold text-white"
                      >
                        {t.save}
                      </button>
                    </div>
                  </div>
                  {staffMsg && (
                    <p className="font-semibold text-[#E02424]">{staffMsg.text}</p>
                  )}
                </form>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Team Gmail Access & Connected Device Management (Shop Owner Admin Only) */}
      {firebaseUser && isOwnerSession && (
        <div className="lg:col-span-2">
          <StaffAndDeviceManager
            lang={state.settings.language}
            t={t}
            ownerEmail={firebaseUser.email || state.settings.shopOwnerEmail}
            shopCode={state.settings.shopCode || shopCodeForOwner(effectiveOwnerUid)}
            invites={ownerStaffInvites}
            devices={ownerDevices}
            actionLoading={accessActionLoading}
            onInviteOrApproveStaff={onInviteOrApproveStaff}
            onRemoveStaffAccess={onRemoveStaffAccess}
            onUpdateStaffPinDirect={onUpdateStaffPinDirect}
            onChangeStaffGmailDirect={onChangeStaffGmailDirect}
            onUpdateDeviceStatus={onUpdateDeviceStatus}
            onRenameDevice={onRenameDevice}
            onRemoveDevice={onRemoveDevice}
          />
        </div>
      )}

      {/* Firebase Cloud Sync */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs">
        <div className="flex items-center justify-between gap-2 border-b border-gray-100 pb-3">
          <div className="flex items-center gap-2">
            <Cloud className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.firebaseCloudSync}</h2>
          </div>
          {firebaseUser && isOwnerSession && (
            <button
              type="button"
              onClick={onOpenShopSetupModal}
              className="text-[11px] font-bold text-[#1565C0] hover:underline"
            >
              {t.cloudConnectShopPromptBtn}
            </button>
          )}
        </div>

        {firebaseUser ? (
          <div className="space-y-3">
            {!isOwnerSession && (
              <div className="rounded-xl border border-blue-200 bg-blue-50/80 p-3 space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="inline-block rounded-full bg-[#1565C0] px-2 py-0.5 text-[10px] font-extrabold text-white">
                      {t.cloudConnectedAdminShopLabel}
                    </span>
                    <p className="mt-1 font-bold text-[#0D2B5C]">
                      Admin: {state.settings.shopOwnerEmail || effectiveOwnerUid}
                    </p>
                    {state.settings.shopCode && (
                      <p className="font-mono-num text-[11px] text-gray-600">
                        {t.cloudShopCodeLabel}: <strong>{state.settings.shopCode}</strong>
                      </p>
                    )}
                  </div>
                  <button
                    type="button"
                    disabled={accessActionLoading}
                    onClick={() => void onDisconnectAdminShop()}
                    className="rounded-xl border border-amber-300 bg-amber-50 px-3 py-1.5 text-[11px] font-extrabold text-amber-900 hover:bg-amber-100 disabled:opacity-50"
                  >
                    {t.cloudLeaveAdminShopBtn}
                  </button>
                </div>
                {currentAccount && (
                  <div className="flex flex-wrap gap-1 pt-0.5">
                    {Array.from(getEffectivePermissions(currentAccount)).map((perm) => (
                      <span
                        key={perm}
                        className="rounded-md border border-blue-200 bg-white px-2 py-0.5 text-[10px] font-semibold text-[#0D2B5C]"
                      >
                        {permissionTitle(perm, state.settings.language)}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            )}

            <div className="rounded-xl bg-emerald-50 p-3 text-emerald-900">
              <p className="font-bold">{firebaseUser.displayName || 'Google Account'}</p>
              <p className="text-[11px]">{firebaseUser.email}</p>
              <p className="mt-1 text-[11px] text-emerald-700">
                Pending Queue: <strong>{pendingCount}</strong>
                {state.settings.lastCloudSyncAt > 0 &&
                  ` • Last sync: ${formatDateTime(state.settings.lastCloudSyncAt, state.settings.language)}`}
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                disabled={syncing}
                onClick={onSyncAll}
                className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
              >
                {t.pushToCloud} & Sync
              </button>
              <button
                disabled={syncing}
                onClick={onPullCloud}
                className="rounded-xl border border-[#1565C0] px-4 py-2 font-bold text-[#1565C0] hover:bg-blue-50 disabled:opacity-50"
              >
                {t.pullFromCloud}
              </button>
              <button
                disabled={accessActionLoading}
                onClick={() => void onSignOutCloud()}
                className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-700"
              >
                {t.signOut}
              </button>
            </div>
          </div>
        ) : (
          <div className="space-y-2.5">
            <p className="text-gray-600">{t.googlePersonalGmailHint}</p>
            <button
              disabled={authLoading || accessActionLoading}
              onClick={handleGoogleLogin}
              className="rounded-xl bg-[#1565C0] px-4 py-2.5 font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-60"
            >
              {authLoading || accessActionLoading
                ? state.settings.language === 'bn'
                  ? 'ব্রাউজারে সাইন-ইন সম্পন্ন করুন...'
                  : 'Complete sign-in in browser...'
                : t.googleSignIn}
            </button>
            {authError && <p className="text-red-600">{authError}</p>}
          </div>
        )}
        {syncNotice && <p className="rounded-lg bg-gray-100 px-3 py-2 text-gray-700">{syncNotice}</p>}
      </div>

      {/* Google Sheets Apps Script */}
      {canConfigureSheets && (
        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs">
          <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
            <FileSpreadsheet className="h-5 w-5 text-[#0E9F6E]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.googleSheetsSync}</h2>
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.appsScriptUrl}</label>
            <input
              value={appsScriptUrl}
              onChange={(e) => setAppsScriptUrl(e.target.value)}
              placeholder="https://script.google.com/macros/s/.../exec"
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.spreadsheetId}</label>
            <input
              value={spreadsheetId}
              onChange={(e) => setSpreadsheetId(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              onClick={() =>
                onUpdateSettings({
                  appsScriptUrl: appsScriptUrl.trim(),
                  spreadsheetId: spreadsheetId.trim(),
                })
              }
              className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
            >
              {t.save}
            </button>
            <button
              onClick={handleTestSheets}
              className="rounded-xl border border-[#0E9F6E] px-4 py-2 font-bold text-[#0E9F6E]"
            >
              {t.testConnection}
            </button>
            {state.settings.appsScriptUrl && (
              <button
                type="button"
                onClick={() => {
                  setAppsScriptUrl('');
                  setSpreadsheetId('');
                  onUpdateSettings({ appsScriptUrl: '', spreadsheetId: '' });
                  setPingMessage(
                    state.settings.language === 'bn'
                      ? 'Google Sheets সংযোগ বিচ্ছিন্ন করা হয়েছে।'
                      : 'Google Sheets disconnected.'
                  );
                }}
                className="rounded-xl border border-red-200 bg-red-50 px-3.5 py-2 font-bold text-[#E02424] hover:bg-red-100"
              >
                {state.settings.language === 'bn' ? 'ডিসকানেক্ট' : 'Disconnect'}
              </button>
            )}
          </div>
          {pingMessage && <p className="rounded-lg bg-gray-100 px-3 py-2 text-gray-700">{pingMessage}</p>}
        </div>
      )}

      {/* Backup & Restore */}
      {canBackupRestore && (
        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs">
          <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
            <DatabaseBackup className="h-5 w-5 text-[#D97706]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.backupAndRestore}</h2>
          </div>

          <div className="flex flex-wrap gap-2">
            <button
              onClick={() => exportStateAsJson(state)}
              className="rounded-xl bg-[#FFC400] px-4 py-2 font-bold text-[#0D2B5C] hover:bg-[#E5AE00]"
            >
              {t.downloadJsonBackup}
            </button>

            <label className="cursor-pointer rounded-xl border border-gray-300 bg-white px-4 py-2 font-bold text-gray-700 hover:bg-gray-50">
              {t.restoreJsonBackup}
              <input type="file" accept=".json,application/json" onChange={handleRestorePlainFile} className="hidden" />
            </label>
          </div>

          <div className="border-t border-gray-100 pt-3 space-y-2">
            <p className="font-semibold text-gray-700">{t.decryptAndroidBackup}</p>
            <input
              type="password"
              placeholder="MRSHOP_KEY_V1:..."
              value={recoveryKey}
              onChange={(e) => setRecoveryKey(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
            <label className="inline-block cursor-pointer rounded-xl bg-[#0D2B5C] px-4 py-2 font-bold text-white">
              Select Encrypted Android Backup (.json)
              <input type="file" accept=".json,application/json" onChange={handleRestoreEncryptedAndroid} className="hidden" />
            </label>
          </div>
          {backupMessage && <p className="rounded-lg bg-amber-50 px-3 py-2 text-amber-900">{backupMessage}</p>}
        </div>
      )}

      {/* Shop Info & PIN Security */}
      {canChangeSettings && (
        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-4 text-xs">
          <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
            <Store className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.shopSettings}</h2>
          </div>

          <div className="space-y-3">
            {/* Shop Logo Upload */}
            <div className="flex flex-wrap items-center gap-3 rounded-xl border border-dashed border-gray-200 bg-gray-50/60 p-3">
              <div className="flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-xl border border-gray-200 bg-white">
                {shopLogoData ? (
                  <img
                    src={shopLogoData}
                    alt={t.shopLogoLabel}
                    className="h-full w-full object-contain"
                  />
                ) : (
                  <Store className="h-6 w-6 text-gray-300" />
                )}
              </div>
              <div className="min-w-0 flex-1 space-y-1.5">
                <p className="font-bold text-[#0D2B5C]">{t.shopLogoLabel}</p>
                <div className="flex flex-wrap items-center gap-2">
                  <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg bg-[#DCE8FF] px-3 py-1.5 font-bold text-[#1565C0] hover:bg-[#1565C0] hover:text-white">
                    <ImagePlus className="h-3.5 w-3.5" />
                    <span>{t.chooseLogoLabel}</span>
                    <input
                      type="file"
                      accept="image/*"
                      className="hidden"
                      onChange={async (e) => {
                        const file = e.target.files?.[0];
                        e.target.value = '';
                        if (!file) return;
                        try {
                          const dataUrl = await compressShopLogoFile(file);
                          if (dataUrl) {
                            setShopLogoData(dataUrl);
                            setProfileSavedMsg('');
                          }
                        } catch {
                          // ignore invalid image
                        }
                      }}
                    />
                  </label>
                  {shopLogoData && (
                    <button
                      type="button"
                      onClick={() => {
                        setShopLogoData('');
                        setProfileSavedMsg('');
                      }}
                      className="inline-flex items-center gap-1 rounded-lg bg-red-50 px-2.5 py-1.5 font-bold text-red-700 hover:bg-red-100"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      <span>{t.removeLogoLabel}</span>
                    </button>
                  )}
                </div>
              </div>
            </div>

            <input
              placeholder={t.shopName}
              value={shopName}
              onChange={(e) => setShopName(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
            <input
              placeholder={t.shopPhone}
              value={shopPhone}
              onChange={(e) => setShopPhone(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
            <input
              placeholder={t.shopAddress}
              value={shopAddress}
              onChange={(e) => setShopAddress(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
            <input
              placeholder={`${t.facebookPageUrlLabel} (https://facebook.com/...)`}
              value={facebookPageUrl}
              onChange={(e) => setFacebookPageUrl(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => {
                  onSaveShopProfile({
                    shopName: shopName.trim() || 'MR Shop',
                    shopPhone: shopPhone.trim(),
                    shopAddress: shopAddress.trim(),
                    shopLogoData,
                    facebookPageUrl: facebookPageUrl.trim(),
                  });
                  setProfileSavedMsg(
                    state.settings.language === 'bn'
                      ? 'দোকানের তথ্য ও লোগো সংরক্ষিত হয়েছে।'
                      : 'Shop info & logo saved.'
                  );
                }}
                className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white hover:bg-[#0D2B5C]"
              >
                {t.save}
              </button>
              {profileSavedMsg && (
                <span className="text-[11px] font-semibold text-emerald-700">{profileSavedMsg}</span>
              )}
            </div>
          </div>

          <form onSubmit={handleSetPin} className="border-t border-gray-100 pt-3 space-y-2">
            <div className="flex items-center justify-between">
              <span className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
                <ShieldCheck className="h-4 w-4 text-[#0E9F6E]" />
                {t.pinLock}
              </span>
              {state.settings.pinEnabled && (
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={onLockNow}
                    className="flex items-center gap-1 rounded-lg bg-amber-100 px-2.5 py-1 font-bold text-amber-800"
                  >
                    <Lock className="h-3 w-3" />
                    {t.lockNow}
                  </button>
                  <button
                    type="button"
                    onClick={() => onUpdateSettings({ pinEnabled: false })}
                    className="rounded-lg bg-red-100 px-2.5 py-1 font-bold text-red-700"
                  >
                    Disable
                  </button>
                </div>
              )}
            </div>
            <div className="flex gap-2">
              <input
                type="password"
                inputMode="numeric"
                minLength={6}
                maxLength={8}
                placeholder={t.pinSixToEightHint}
                value={newPin}
                onChange={(e) => {
                  setNewPin(e.target.value.replace(/\D/g, '').slice(0, 8));
                  if (lockPinError) setLockPinError('');
                }}
                className="flex-1 rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
              />
              <button type="submit" className="rounded-xl bg-[#0D2B5C] px-4 py-2 font-bold text-white">
                {t.enablePin}
              </button>
            </div>
            {lockPinError && <p className="text-[11px] font-bold text-[#E02424]">{lockPinError}</p>}
          </form>

          {/* Minimum Stock Threshold Settings */}
          <div className="border-t border-gray-100 pt-3 space-y-2.5">
            <div className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
              <SlidersHorizontal className="h-4 w-4 text-[#1565C0]" />
              <span>{t.thresholdSettingsTitle}</span>
            </div>
            <div>
              <label className="mb-1 block font-semibold text-gray-700">{t.defaultMinThresholdLabel}</label>
              <input
                type="number"
                min={1}
                max={9999}
                value={minThreshold}
                onChange={(e) => setMinThreshold(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
              />
            </div>
            <label className="flex items-center justify-between gap-2 cursor-pointer">
              <span className="text-gray-700">{t.useGlobalThresholdLabel}</span>
              <input
                type="checkbox"
                checked={useGlobalThreshold}
                onChange={(e) => setUseGlobalThreshold(e.target.checked)}
                className="h-4 w-4 accent-[#1565C0]"
              />
            </label>
            <label className="flex items-center justify-between gap-2 cursor-pointer">
              <span className="text-gray-700">{t.enableDashboardStockAlerts}</span>
              <input
                type="checkbox"
                checked={notifyLowStock}
                onChange={(e) => setNotifyLowStock(e.target.checked)}
                className="h-4 w-4 accent-[#1565C0]"
              />
            </label>
            <button
              type="button"
              onClick={() => {
                const parsed = Math.max(1, Math.min(9999, Math.trunc(Number(minThreshold) || 5)));
                onUpdateThresholdSettings({
                  defaultThreshold: parsed,
                  useGlobalThreshold,
                  notifyLowStock,
                  applyToAllProducts: false,
                });
                setThresholdSavedMsg(t.thresholdUpdatedMsg);
              }}
              className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
            >
              {t.save}
            </button>
            {thresholdSavedMsg && (
              <p className="rounded-lg bg-emerald-50 px-3 py-1.5 text-emerald-800">{thresholdSavedMsg}</p>
            )}
          </div>
        </div>
      )}

      {/* MR Shop AI Connection (PC & Web) */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs lg:col-span-2">
        <div className="flex items-center justify-between border-b border-gray-100 pb-3">
          <div className="flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.aiSettingsTitle}</h2>
          </div>
          <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-[11px] font-bold text-[#1565C0]">
            {aiGeminiKey.trim() ? t.aiModeGeminiKey : t.aiModeFirebaseAi}
          </span>
        </div>
        <p className="text-gray-600">{t.aiSetupRequiredDesc}</p>
        <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.aiGeminiKeyLabel}</label>
            <input
              type="password"
              value={aiGeminiKey}
              onChange={(e) => setAiGeminiKey(e.target.value)}
              placeholder={t.aiGeminiKeyPlaceholder}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.aiAppCheckDebugLabel}</label>
            <input
              type="text"
              value={aiDebugToken}
              onChange={(e) => setAiDebugToken(e.target.value)}
              placeholder={t.aiAppCheckDebugPlaceholder}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.aiRecaptchaSiteKeyLabel}</label>
            <input
              type="text"
              value={aiSiteKey}
              onChange={(e) => setAiSiteKey(e.target.value)}
              placeholder="6L..."
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => {
              const saved = saveWebAiConfig({
                geminiApiKey: aiGeminiKey,
                appCheckDebugToken: aiDebugToken,
                recaptchaSiteKey: aiSiteKey,
              });
              setAiGeminiKey(saved.geminiApiKey);
              setAiDebugToken(saved.appCheckDebugToken);
              setAiSiteKey(saved.recaptchaSiteKey);
              setAiSavedMsg(
                state.settings.language === 'bn'
                  ? 'AI কনফিগারেশন এই ডিভাইসে সংরক্ষিত হয়েছে।'
                  : 'AI configuration saved locally on this device.'
              );
            }}
            className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
          >
            {t.save}
          </button>
          <button
            type="button"
            onClick={() => {
              clearWebAiConfig();
              setAiGeminiKey('');
              setAiDebugToken('');
              setAiSiteKey('');
              setAiSavedMsg(
                state.settings.language === 'bn' ? 'AI সেটিংস রিসেট করা হয়েছে।' : 'AI configuration cleared.'
              );
            }}
            className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-700"
          >
            {t.aiClearConfig}
          </button>
        </div>
        {aiSavedMsg && (
          <p className="rounded-lg bg-emerald-50 px-3 py-1.5 text-emerald-800">{aiSavedMsg}</p>
        )}
      </div>
    </div>
  );
}
