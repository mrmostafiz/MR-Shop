import { useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Laptop,
  LogOut,
  RefreshCw,
  Search,
  ShieldAlert,
  Store,
  UserPlus,
  X,
} from 'lucide-react';
import type { WebStrings } from '../i18n/strings';
import { getDefaultWebDeviceName } from '../sync/cloudAccessHelpers';
import type { GoogleShopSetupState, LanguageCode, ShopProfileIndexCloud } from '../types';

interface ModalProps {
  setupState: GoogleShopSetupState;
  lang: LanguageCode;
  t: WebStrings;
  lookupLoading: boolean;
  actionLoading: boolean;
  canDismiss?: boolean;
  onDismiss?: () => void;
  onStartOwnShop: (customDeviceName?: string) => Promise<void>;
  onLookupShop: (query: string) => Promise<void>;
  onSendJoinRequest: (params: {
    targetShop: ShopProfileIndexCloud;
    requestedRole: 'MANAGER' | 'SALES_STAFF';
    staffName?: string;
    customDeviceName?: string;
  }) => Promise<void>;
  onRefreshStatus: () => Promise<void>;
  onCancelPending: (accessDocId: string) => Promise<void>;
  onSignOutCloud: () => Promise<void>;
}

export function GoogleShopConnectModal({
  setupState,
  lang,
  t,
  lookupLoading,
  actionLoading,
  canDismiss = false,
  onDismiss,
  onStartOwnShop,
  onLookupShop,
  onSendJoinRequest,
  onRefreshStatus,
  onCancelPending,
  onSignOutCloud,
}: ModalProps) {
  const [tab, setTab] = useState<'join' | 'own'>('join');
  const [shopQuery, setShopQuery] = useState('');
  const [requestedRole, setRequestedRole] = useState<'MANAGER' | 'SALES_STAFF'>('SALES_STAFF');
  const [deviceName, setDeviceName] = useState(() => getDefaultWebDeviceName());

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-[2px]">
      <div className="w-full max-w-lg rounded-3xl border border-gray-200 bg-white shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="flex items-center justify-between bg-[#0D2B5C] px-5 py-4 text-white">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#FFC400] text-[#0D2B5C]">
              <Store className="h-5 w-5" />
            </div>
            <div>
              <h3 className="text-sm font-extrabold">{t.cloudShopSetupTitle}</h3>
              {setupState.type === 'CHOOSE_MODE' && (
                <p className="text-[11px] text-white/80">{setupState.email}</p>
              )}
            </div>
          </div>
          {canDismiss && onDismiss && (
            <button
              type="button"
              onClick={onDismiss}
              className="rounded-lg p-1.5 text-white/80 hover:bg-white/15 hover:text-white"
              aria-label={t.close}
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        <div className="p-5 space-y-4">
          {setupState.type === 'CHOOSE_MODE' && (
            <>
              {/* Mode Switch */}
              <div className="grid grid-cols-2 gap-1.5 rounded-2xl bg-gray-100 p-1">
                <button
                  type="button"
                  onClick={() => setTab('join')}
                  className={`flex items-center justify-center gap-1.5 rounded-xl py-2 px-3 text-xs font-extrabold transition ${
                    tab === 'join'
                      ? 'bg-[#1565C0] text-white shadow-sm'
                      : 'text-gray-600 hover:text-[#0D2B5C]'
                  }`}
                >
                  <UserPlus className="h-3.5 w-3.5" />
                  <span>{t.cloudJoinExistingShopTab}</span>
                </button>
                <button
                  type="button"
                  onClick={() => setTab('own')}
                  className={`flex items-center justify-center gap-1.5 rounded-xl py-2 px-3 text-xs font-extrabold transition ${
                    tab === 'own'
                      ? 'bg-[#1565C0] text-white shadow-sm'
                      : 'text-gray-600 hover:text-[#0D2B5C]'
                  }`}
                >
                  <Store className="h-3.5 w-3.5" />
                  <span>{t.cloudCreateOwnShopTab}</span>
                </button>
              </div>

              {tab === 'join' ? (
                <div className="space-y-3">
                  <div>
                    <label className="mb-1.5 block text-xs font-bold text-gray-700">
                      {t.cloudOwnerEmailOrCodeLabel}
                    </label>
                    <div className="flex gap-2">
                      <input
                        type="text"
                        value={shopQuery}
                        onChange={(e) => setShopQuery(e.target.value)}
                        placeholder="owner@gmail.com / ABCD1234"
                        className="flex-1 rounded-xl border border-gray-300 px-3 py-2 text-sm text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
                      />
                      <button
                        type="button"
                        disabled={lookupLoading || !shopQuery.trim()}
                        onClick={() => void onLookupShop(shopQuery)}
                        className="inline-flex items-center gap-1.5 rounded-xl bg-[#FFC400] px-3.5 py-2 text-xs font-extrabold text-[#0D2B5C] hover:bg-[#E5AE00] disabled:opacity-50"
                      >
                        <Search className="h-3.5 w-3.5" />
                        <span>{lookupLoading ? '...' : t.cloudFindShopBtn}</span>
                      </button>
                    </div>
                  </div>

                  {setupState.lookupMessage && (
                    <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-semibold text-amber-800">
                      {setupState.lookupMessage === 'NOT_FOUND'
                        ? t.cloudShopNotFoundMsg
                        : setupState.lookupMessage}
                    </div>
                  )}

                  {setupState.lookedUpShop && (
                    <div className="rounded-2xl border border-emerald-200 bg-emerald-50/70 p-3.5 space-y-3">
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <div className="flex items-center gap-1.5 text-sm font-extrabold text-[#0D2B5C]">
                            <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                            <span>{setupState.lookedUpShop.shopName}</span>
                          </div>
                          <p className="text-xs text-gray-600 mt-0.5">
                            Admin: {setupState.lookedUpShop.ownerEmail}
                          </p>
                        </div>
                        <span className="rounded-lg bg-white px-2 py-0.5 font-mono-num text-[11px] font-bold text-[#1565C0] border border-emerald-200">
                          {setupState.lookedUpShop.shopCode}
                        </span>
                      </div>

                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                        <div>
                          <label className="mb-1 block text-[11px] font-bold text-gray-700">
                            {t.cloudRequestedRoleLabel}
                          </label>
                          <select
                            value={requestedRole}
                            onChange={(e) =>
                              setRequestedRole(
                                e.target.value === 'MANAGER' ? 'MANAGER' : 'SALES_STAFF'
                              )
                            }
                            className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs font-bold text-[#0D2B5C]"
                          >
                            <option value="SALES_STAFF">{t.cloudRoleSalesmanLabel}</option>
                            <option value="MANAGER">{t.roleManagerLabel}</option>
                          </select>
                        </div>
                        <div>
                          <label className="mb-1 block text-[11px] font-bold text-gray-700">
                            {t.cloudDeviceNameLabel}
                          </label>
                          <input
                            type="text"
                            value={deviceName}
                            onChange={(e) => setDeviceName(e.target.value)}
                            className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs text-[#0D2B5C]"
                          />
                        </div>
                      </div>

                      <button
                        type="button"
                        disabled={actionLoading}
                        onClick={() =>
                          void onSendJoinRequest({
                            targetShop: setupState.lookedUpShop!,
                            requestedRole,
                            staffName: setupState.displayName,
                            customDeviceName: deviceName,
                          })
                        }
                        className="w-full rounded-xl bg-[#1565C0] py-2.5 text-xs font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
                      >
                        {actionLoading ? '...' : t.cloudSendJoinRequestBtn}
                      </button>
                    </div>
                  )}
                </div>
              ) : (
                <div className="space-y-3 rounded-2xl border border-gray-200 bg-gray-50/70 p-4">
                  <p className="text-xs leading-relaxed text-gray-700">
                    {lang === 'bn'
                      ? 'এই Gmail অ্যাকাউন্টকে মূল অ্যাডমিন (মালিক) হিসেবে সেট করলে আপনি আপনার দোকান, স্টাফ পারমিশন ও সব ডিভাইস নিয়ন্ত্রণ করতে পারবেন।'
                      : 'Set this Gmail as the Shop Owner (Administrator) to sync your shop and approve Managers/Salesmen & devices.'}
                  </p>
                  <div>
                    <label className="mb-1 block text-xs font-bold text-gray-700">
                      {t.cloudDeviceNameLabel}
                    </label>
                    <input
                      type="text"
                      value={deviceName}
                      onChange={(e) => setDeviceName(e.target.value)}
                      className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs text-[#0D2B5C]"
                    />
                  </div>
                  <button
                    type="button"
                    disabled={actionLoading}
                    onClick={() => void onStartOwnShop(deviceName)}
                    className="w-full rounded-xl bg-[#1565C0] py-2.5 text-xs font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
                  >
                    {actionLoading ? '...' : t.cloudCreateOwnShopTab}
                  </button>
                </div>
              )}
            </>
          )}

          {setupState.type === 'PENDING_APPROVAL' && (
            <div className="space-y-4 text-center">
              <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-amber-100 text-amber-600">
                <Clock className="h-7 w-7" />
              </div>
              <div>
                <h4 className="text-base font-extrabold text-[#0D2B5C]">
                  {t.cloudPendingApprovalTitle}
                </h4>
                <p className="mt-1 text-xs leading-relaxed text-gray-600">
                  {t.cloudPendingApprovalDesc}
                </p>
              </div>

              <div className="rounded-2xl border border-gray-200 bg-gray-50 p-3.5 text-left text-xs space-y-1.5">
                <div className="flex justify-between">
                  <span className="text-gray-500">{t.shopName}:</span>
                  <span className="font-bold text-[#0D2B5C]">
                    {setupState.invite.shopName || setupState.invite.ownerEmail}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-gray-500">Admin Gmail:</span>
                  <span className="font-semibold text-gray-700">{setupState.invite.ownerEmail}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-gray-500">{t.cloudRequestedRoleLabel}:</span>
                  <span className="font-bold text-[#1565C0]">
                    {setupState.invite.role === 'MANAGER'
                      ? t.roleManagerLabel
                      : t.cloudRoleSalesmanLabel}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-gray-500">{t.cloudDeviceNameLabel}:</span>
                  <span className="font-medium text-gray-700 flex items-center gap-1">
                    <Laptop className="h-3 w-3" />
                    {setupState.invite.requestedDeviceName || getDefaultWebDeviceName()}
                  </span>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  disabled={actionLoading}
                  onClick={() => void onRefreshStatus()}
                  className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-[#1565C0] py-2.5 px-3 text-xs font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
                >
                  <RefreshCw className="h-3.5 w-3.5" />
                  <span>{t.cloudRefreshStatusBtn}</span>
                </button>
                <button
                  type="button"
                  disabled={actionLoading}
                  onClick={() => void onCancelPending(setupState.invite.id)}
                  className="rounded-xl border border-gray-300 py-2.5 px-3 text-xs font-bold text-gray-700 hover:bg-gray-50 disabled:opacity-50"
                >
                  {t.cloudCancelRequestBtn}
                </button>
              </div>
            </div>
          )}

          {setupState.type === 'BLOCKED_OR_REVOKED' && (
            <div className="space-y-4 text-center">
              <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-red-100 text-[#E02424]">
                <ShieldAlert className="h-7 w-7" />
              </div>
              <div>
                <h4 className="text-base font-extrabold text-[#E02424]">{t.cloudBlockedTitle}</h4>
                <p className="mt-1 text-xs leading-relaxed text-gray-700">
                  {setupState.reason || t.cloudBlockedDesc}
                </p>
              </div>
              <button
                type="button"
                disabled={actionLoading}
                onClick={() => void onRefreshStatus()}
                className="inline-flex w-full items-center justify-center gap-1.5 rounded-xl bg-[#1565C0] py-2.5 text-xs font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                <span>{t.cloudRefreshStatusBtn}</span>
              </button>
            </div>
          )}

          <div className="border-t border-gray-100 pt-3 flex items-center justify-between">
            <button
              type="button"
              disabled={actionLoading}
              onClick={() => void onSignOutCloud()}
              className="inline-flex items-center gap-1.5 text-xs font-bold text-gray-600 hover:text-[#E02424]"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>{t.cloudSwitchGmailBtn}</span>
            </button>
            {canDismiss && onDismiss && (
              <button
                type="button"
                onClick={onDismiss}
                className="text-xs font-bold text-[#1565C0] hover:underline"
              >
                {t.close}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

export function CloudAccessBlockedOverlay({
  status,
  t,
  actionLoading,
  onRefreshStatus,
  onDisconnectShop,
  onSignOutCloud,
}: {
  status: string;
  t: WebStrings;
  actionLoading: boolean;
  onRefreshStatus: () => Promise<void>;
  onDisconnectShop: () => Promise<void>;
  onSignOutCloud: () => Promise<void>;
}) {
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-xs">
      <div className="w-full max-w-md rounded-3xl border border-red-200 bg-white p-6 text-center shadow-2xl space-y-4">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-red-100 text-[#E02424]">
          <AlertTriangle className="h-7 w-7" />
        </div>
        <div>
          <span className="inline-block rounded-full bg-red-100 px-3 py-0.5 text-[11px] font-extrabold text-[#E02424] mb-2">
            {status}
          </span>
          <h3 className="text-lg font-extrabold text-[#0D2B5C]">{t.cloudBlockedTitle}</h3>
          <p className="mt-1.5 text-xs leading-relaxed text-gray-600">{t.cloudBlockedDesc}</p>
        </div>

        <div className="space-y-2 pt-1">
          <button
            type="button"
            disabled={actionLoading}
            onClick={() => void onRefreshStatus()}
            className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#1565C0] py-2.5 text-xs font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
          >
            <RefreshCw className="h-4 w-4" />
            <span>{t.cloudRefreshStatusBtn}</span>
          </button>
          <button
            type="button"
            disabled={actionLoading}
            onClick={() => void onDisconnectShop()}
            className="w-full rounded-xl border border-amber-300 bg-amber-50 py-2.5 text-xs font-extrabold text-amber-900 hover:bg-amber-100 disabled:opacity-50"
          >
            {t.cloudLeaveAdminShopBtn}
          </button>
          <button
            type="button"
            disabled={actionLoading}
            onClick={() => void onSignOutCloud()}
            className="w-full rounded-xl border border-gray-300 py-2.5 text-xs font-bold text-gray-700 hover:bg-gray-50 disabled:opacity-50"
          >
            {t.cloudSwitchGmailBtn}
          </button>
        </div>
      </div>
    </div>
  );
}
