import { useState } from 'react';
import {
  Check,
  CheckCircle2,
  Copy,
  Edit3,
  Globe,
  KeyRound,
  Laptop,
  Mail,
  MailPlus,
  MonitorSmartphone,
  ShieldBan,
  ShieldCheck,
  Smartphone,
  Trash2,
  UserCheck,
  Users,
} from 'lucide-react';
import { formatDateTime, type WebStrings } from '../i18n/strings';
import { getWebDeviceId } from '../sync/cloudMerge';
import type {
  AppPermissionKey,
  DeviceRegistrationCloud,
  LanguageCode,
  ShopAccessInviteCloud,
} from '../types';
import {
  cloudRoleToWebRole,
  defaultPermissionsForRole,
  deserializePermissions,
  EDITABLE_STAFF_PERMISSIONS,
  permissionTitle,
} from '../utils/rolePermissions';
import { isValidPinFormat } from '../utils/passwordHash';

interface Props {
  lang: LanguageCode;
  t: WebStrings;
  ownerEmail: string;
  shopCode: string;
  invites: ShopAccessInviteCloud[];
  devices: DeviceRegistrationCloud[];
  actionLoading: boolean;
  onInviteOrApproveStaff: (params: {
    staffEmail: string;
    staffName: string;
    role: 'MANAGER' | 'SALES_STAFF';
    permissions: AppPermissionKey[];
    status?: string;
  }) => Promise<{ ok: boolean; error?: string }>;
  onRemoveStaffAccess: (invite: ShopAccessInviteCloud) => Promise<void>;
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
  onUpdateDeviceStatus: (deviceId: string, status: string) => Promise<void>;
  onRenameDevice: (deviceId: string, newName: string) => Promise<void>;
  onRemoveDevice: (deviceId: string) => Promise<void>;
}

export function StaffAndDeviceManager({
  lang,
  t,
  ownerEmail,
  shopCode,
  invites,
  devices,
  actionLoading,
  onInviteOrApproveStaff,
  onRemoveStaffAccess,
  onUpdateStaffPinDirect,
  onChangeStaffGmailDirect,
  onUpdateDeviceStatus,
  onRenameDevice,
  onRemoveDevice,
}: Props) {
  const selfDeviceId = getWebDeviceId();
  const [subTab, setSubTab] = useState<'staff' | 'devices'>('staff');
  const [copiedCode, setCopiedCode] = useState(false);

  // Invite / Edit Staff form state
  const [editorOpen, setEditorOpen] = useState(false);
  const [staffEmail, setStaffEmail] = useState('');
  const [staffName, setStaffName] = useState('');
  const [role, setRole] = useState<'MANAGER' | 'SALES_STAFF'>('SALES_STAFF');
  const [permissions, setPermissions] = useState<AppPermissionKey[]>(() =>
    defaultPermissionsForRole('CASHIER')
  );
  const [formMsg, setFormMsg] = useState('');

  // Direct Admin Staff PIN / Gmail Editor
  const [pinTargetId, setPinTargetId] = useState<string | null>(null);
  const [directPin, setDirectPin] = useState('');
  const [gmailTargetId, setGmailTargetId] = useState<string | null>(null);
  const [directGmail, setDirectGmail] = useState('');
  const [directFeedback, setDirectFeedback] = useState<{
    id: string;
    ok: boolean;
    text: string;
  } | null>(null);

  // Device rename state
  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameText, setRenameText] = useState('');

  const pendingCount = invites.filter((i) => i.status === 'PENDING').length;

  function openNewInvite() {
    setStaffEmail('');
    setStaffName('');
    setRole('SALES_STAFF');
    setPermissions(defaultPermissionsForRole('CASHIER'));
    setFormMsg('');
    setEditorOpen(true);
  }

  function openEditInvite(inv: ShopAccessInviteCloud) {
    const normalizedRole = inv.role === 'MANAGER' ? 'MANAGER' : 'SALES_STAFF';
    setStaffEmail(inv.staffEmail);
    setStaffName(inv.staffName);
    setRole(normalizedRole);
    setPermissions(deserializePermissions(inv.permissions, cloudRoleToWebRole(normalizedRole)));
    setFormMsg('');
    setEditorOpen(true);
  }

  function togglePerm(p: AppPermissionKey) {
    setPermissions((prev) => (prev.includes(p) ? prev.filter((x) => x !== p) : [...prev, p]));
  }

  async function handleSaveInvite(e: React.FormEvent) {
    e.preventDefault();
    setFormMsg('');
    const res = await onInviteOrApproveStaff({
      staffEmail: staffEmail.trim().toLowerCase(),
      staffName: staffName.trim(),
      role,
      permissions:
        permissions.length > 0 ? permissions : defaultPermissionsForRole(cloudRoleToWebRole(role)),
      status: 'ACTIVE',
    });
    if (!res.ok) {
      setFormMsg(res.error || 'Error');
    } else {
      setEditorOpen(false);
    }
  }

  function copyShopCode() {
    if (!shopCode) return;
    void navigator.clipboard?.writeText(shopCode);
    setCopiedCode(true);
    window.setTimeout(() => setCopiedCode(false), 1800);
  }

  function statusBadge(status: string) {
    switch (status) {
      case 'ACTIVE':
        return (
          <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[11px] font-extrabold text-[#0E9F6E]">
            {t.cloudStatusActive}
          </span>
        );
      case 'PENDING':
        return (
          <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-extrabold text-amber-800">
            {t.cloudStatusPending}
          </span>
        );
      case 'BLOCKED':
        return (
          <span className="rounded-full bg-red-100 px-2.5 py-0.5 text-[11px] font-extrabold text-[#E02424]">
            {t.cloudStatusBlocked}
          </span>
        );
      default:
        return (
          <span className="rounded-full bg-gray-200 px-2.5 py-0.5 text-[11px] font-extrabold text-gray-700">
            {t.cloudStatusRevoked}
          </span>
        );
    }
  }

  function platformIcon(platform: string) {
    if (platform === 'ANDROID') return <Smartphone className="h-4 w-4 text-[#0E9F6E]" />;
    if (platform === 'DESKTOP') return <Laptop className="h-4 w-4 text-[#1565C0]" />;
    return <Globe className="h-4 w-4 text-indigo-600" />;
  }

  return (
    <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-xs space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <MonitorSmartphone className="h-5 w-5 text-[#1565C0]" />
          <h3 className="text-base font-extrabold text-[#0D2B5C]">{t.cloudAccessSectionTitle}</h3>
        </div>
      </div>

      {/* Owner Shop Share Info */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-blue-200 bg-blue-50/70 p-3.5 text-xs">
        <div>
          <span className="inline-flex items-center gap-1 rounded-full bg-[#1565C0] px-2.5 py-0.5 text-[10px] font-extrabold text-white">
            <ShieldCheck className="h-3 w-3" />
            {t.cloudOwnerShopBanner}
          </span>
          <p className="mt-1 font-bold text-[#0D2B5C]">{ownerEmail}</p>
        </div>

        {shopCode && (
          <div className="flex items-center gap-2 rounded-xl bg-white px-3 py-1.5 border border-blue-200">
            <span className="text-gray-500 font-semibold">{t.cloudShopCodeLabel}:</span>
            <span className="font-mono-num text-sm font-extrabold tracking-wider text-[#0D2B5C]">
              {shopCode}
            </span>
            <button
              type="button"
              onClick={copyShopCode}
              className="inline-flex items-center gap-1 rounded-lg bg-[#FFC400] px-2 py-1 text-[11px] font-extrabold text-[#0D2B5C] hover:bg-[#E5AE00]"
            >
              {copiedCode ? <Check className="h-3 w-3" /> : <Copy className="h-3 w-3" />}
              <span>{copiedCode ? t.cloudCopiedMsg : t.cloudCopyCodeBtn}</span>
            </button>
          </div>
        )}
      </div>

      {/* Sub-tabs */}
      <div className="grid grid-cols-2 gap-2 rounded-xl bg-gray-100 p-1">
        <button
          type="button"
          onClick={() => setSubTab('staff')}
          className={`flex items-center justify-center gap-2 rounded-lg py-2 px-3 text-xs font-extrabold transition ${
            subTab === 'staff'
              ? 'bg-white text-[#0D2B5C] shadow-xs'
              : 'text-gray-600 hover:text-[#0D2B5C]'
          }`}
        >
          <Users className="h-4 w-4" />
          <span>{t.cloudStaffTab}</span>
          {pendingCount > 0 && (
            <span className="rounded-full bg-[#FFC400] px-1.5 py-0.5 text-[10px] font-extrabold text-[#0D2B5C]">
              {pendingCount}
            </span>
          )}
        </button>

        <button
          type="button"
          onClick={() => setSubTab('devices')}
          className={`flex items-center justify-center gap-2 rounded-lg py-2 px-3 text-xs font-extrabold transition ${
            subTab === 'devices'
              ? 'bg-white text-[#0D2B5C] shadow-xs'
              : 'text-gray-600 hover:text-[#0D2B5C]'
          }`}
        >
          <MonitorSmartphone className="h-4 w-4" />
          <span>
            {t.cloudDevicesTab} ({devices.length})
          </span>
        </button>
      </div>

      {/* Staff Gmail Access Panel */}
      {subTab === 'staff' && (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs text-gray-600">{t.cloudInviteStaffGmailTitle}</p>
            <button
              type="button"
              onClick={openNewInvite}
              className="inline-flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-3 py-2 text-xs font-extrabold text-white hover:bg-[#0D2B5C]"
            >
              <MailPlus className="h-3.5 w-3.5" />
              <span>{t.addStaffAccountLabel}</span>
            </button>
          </div>

          {editorOpen && (
            <form
              onSubmit={(e) => void handleSaveInvite(e)}
              className="rounded-2xl border border-blue-200 bg-blue-50/40 p-4 space-y-3"
            >
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                <div>
                  <label className="mb-1 block text-[11px] font-bold text-gray-700">
                    {t.cloudStaffEmailLabel} *
                  </label>
                  <input
                    type="email"
                    required
                    value={staffEmail}
                    onChange={(e) => setStaffEmail(e.target.value)}
                    placeholder="manager@gmail.com"
                    className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs text-[#0D2B5C]"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] font-bold text-gray-700">
                    {t.fullNameLabel}
                  </label>
                  <input
                    type="text"
                    value={staffName}
                    onChange={(e) => setStaffName(e.target.value)}
                    placeholder="Kamal Hasan"
                    className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs text-[#0D2B5C]"
                  />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] font-bold text-gray-700">
                    {t.roleLabel}
                  </label>
                  <select
                    value={role}
                    onChange={(e) => {
                      const next = e.target.value === 'MANAGER' ? 'MANAGER' : 'SALES_STAFF';
                      setRole(next);
                      setPermissions(defaultPermissionsForRole(cloudRoleToWebRole(next)));
                    }}
                    className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs font-bold text-[#0D2B5C]"
                  >
                    <option value="SALES_STAFF">{t.cloudRoleSalesmanLabel}</option>
                    <option value="MANAGER">{t.roleManagerLabel}</option>
                  </select>
                </div>
              </div>

              <div>
                <p className="mb-1.5 text-[11px] font-bold text-gray-700">
                  {t.cloudPermissionsLabel}
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-1.5">
                  {EDITABLE_STAFF_PERMISSIONS.map((perm) => (
                    <label
                      key={perm}
                      className="flex cursor-pointer items-center gap-2 rounded-lg border border-gray-200 bg-white px-2.5 py-1.5 text-[11px] font-medium text-[#0D2B5C]"
                    >
                      <input
                        type="checkbox"
                        checked={permissions.includes(perm)}
                        onChange={() => togglePerm(perm)}
                        className="h-3.5 w-3.5 rounded accent-[#1565C0]"
                      />
                      <span>{permissionTitle(perm, lang)}</span>
                    </label>
                  ))}
                </div>
              </div>

              {formMsg && <p className="text-xs font-bold text-[#E02424]">{formMsg}</p>}

              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setEditorOpen(false)}
                  className="rounded-xl border border-gray-300 bg-white px-3.5 py-1.5 text-xs font-bold text-gray-600"
                >
                  {t.cancel}
                </button>
                <button
                  type="submit"
                  disabled={actionLoading}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#0E9F6E] px-4 py-1.5 text-xs font-extrabold text-white disabled:opacity-50"
                >
                  <UserCheck className="h-3.5 w-3.5" />
                  <span>{t.cloudGrantAccessBtn}</span>
                </button>
              </div>
            </form>
          )}

          {invites.length === 0 ? (
            <div className="rounded-xl border border-dashed border-gray-300 p-5 text-center text-xs text-gray-500">
              {t.cloudNoStaffInvitesMsg}
            </div>
          ) : (
            <div className="space-y-2.5">
              {invites.map((inv) => {
                const roleEnum = inv.role === 'MANAGER' ? 'MANAGER' : 'SALES_STAFF';
                const perms = deserializePermissions(inv.permissions, cloudRoleToWebRole(roleEnum));
                return (
                  <div
                    key={inv.id}
                    className={`rounded-2xl border p-3.5 space-y-2.5 ${
                      inv.status === 'PENDING'
                        ? 'border-amber-300 bg-amber-50/50'
                        : 'border-gray-200 bg-gray-50/50'
                    }`}
                  >
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="text-sm font-extrabold text-[#0D2B5C]">
                            {inv.staffName || inv.staffEmail}
                          </span>
                          {statusBadge(inv.status)}
                          <span className="rounded-full bg-[#DCE8FF] px-2 py-0.5 text-[10px] font-extrabold text-[#1565C0]">
                            {roleEnum === 'MANAGER'
                              ? t.roleManagerLabel
                              : t.cloudRoleSalesmanLabel}
                          </span>
                        </div>
                        <p className="text-xs text-gray-600 mt-0.5">{inv.staffEmail}</p>
                        {inv.requestedDeviceName && (
                          <p className="text-[11px] text-gray-500 mt-0.5 flex items-center gap-1">
                            {platformIcon(inv.requestedPlatform)}
                            <span>
                              {inv.requestedPlatform || 'DEVICE'}: {inv.requestedDeviceName}
                            </span>
                          </p>
                        )}
                      </div>

                      <div className="flex flex-wrap items-center gap-1.5">
                        {inv.status !== 'ACTIVE' && (
                          <button
                            type="button"
                            disabled={actionLoading}
                            onClick={() =>
                              void onInviteOrApproveStaff({
                                staffEmail: inv.staffEmail,
                                staffName: inv.staffName,
                                role: roleEnum,
                                permissions: perms,
                                status: 'ACTIVE',
                              })
                            }
                            className="inline-flex items-center gap-1 rounded-lg bg-[#0E9F6E] px-2.5 py-1.5 text-[11px] font-extrabold text-white hover:bg-emerald-700 disabled:opacity-50"
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" />
                            <span>
                              {inv.status === 'PENDING' ? t.cloudApproveBtn : t.cloudAllowBtn}
                            </span>
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => {
                            setGmailTargetId(null);
                            setDirectFeedback(null);
                            setPinTargetId((cur) => (cur === inv.id ? null : inv.id));
                            setDirectPin('');
                          }}
                          className="inline-flex items-center gap-1 rounded-lg border border-blue-200 bg-blue-50 px-2.5 py-1.5 text-[11px] font-bold text-[#1565C0] hover:bg-blue-100"
                        >
                          <KeyRound className="h-3 w-3" />
                          <span>{t.staffSetPinBtn}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setPinTargetId(null);
                            setDirectFeedback(null);
                            setGmailTargetId((cur) => (cur === inv.id ? null : inv.id));
                            setDirectGmail(inv.staffEmail);
                          }}
                          className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1.5 text-[11px] font-bold text-indigo-700 hover:bg-indigo-100"
                        >
                          <Mail className="h-3 w-3" />
                          <span>{t.staffChangeGmailBtn}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => openEditInvite(inv)}
                          className="inline-flex items-center gap-1 rounded-lg border border-gray-300 bg-white px-2.5 py-1.5 text-[11px] font-bold text-[#0D2B5C] hover:bg-gray-50"
                        >
                          <Edit3 className="h-3 w-3" />
                          <span>{t.edit}</span>
                        </button>
                        {inv.status !== 'BLOCKED' && (
                          <button
                            type="button"
                            disabled={actionLoading}
                            onClick={() =>
                              void onInviteOrApproveStaff({
                                staffEmail: inv.staffEmail,
                                staffName: inv.staffName,
                                role: roleEnum,
                                permissions: perms,
                                status: 'BLOCKED',
                              })
                            }
                            className="inline-flex items-center gap-1 rounded-lg border border-red-200 bg-white px-2.5 py-1.5 text-[11px] font-bold text-[#E02424] hover:bg-red-50 disabled:opacity-50"
                          >
                            <ShieldBan className="h-3 w-3" />
                            <span>{t.cloudBlockBtn}</span>
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={actionLoading}
                          onClick={() => void onRemoveStaffAccess(inv)}
                          className="inline-flex items-center gap-1 rounded-lg border border-gray-200 bg-white px-2 py-1.5 text-[11px] font-bold text-gray-500 hover:text-[#E02424] disabled:opacity-50"
                          title={t.cloudRemoveBtn}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>

                    {pinTargetId === inv.id && (
                      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-blue-200 bg-white p-2.5">
                        <input
                          type="password"
                          inputMode="numeric"
                          maxLength={8}
                          value={directPin}
                          onChange={(e) => setDirectPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                          placeholder={t.staffNewPinLabel}
                          className="flex-1 min-w-[160px] rounded-xl border border-gray-300 px-3 py-1.5 font-mono-num text-xs text-[#0D2B5C]"
                        />
                        <button
                          type="button"
                          disabled={actionLoading}
                          onClick={async () => {
                            if (!isValidPinFormat(directPin)) {
                              setDirectFeedback({ id: inv.id, ok: false, text: t.pinFormatError });
                              return;
                            }
                            const res = await onUpdateStaffPinDirect({
                              invite: inv,
                              newPin: directPin,
                            });
                            if (!res.ok) {
                              setDirectFeedback({
                                id: inv.id,
                                ok: false,
                                text: res.error || t.pinFormatError,
                              });
                              return;
                            }
                            setPinTargetId(null);
                            setDirectPin('');
                            setDirectFeedback({
                              id: inv.id,
                              ok: true,
                              text: t.pinUpdatedSuccessMsg,
                            });
                          }}
                          className="rounded-xl bg-[#1565C0] px-3 py-1.5 text-xs font-extrabold text-white disabled:opacity-50"
                        >
                          {t.save}
                        </button>
                        <button
                          type="button"
                          onClick={() => setPinTargetId(null)}
                          className="rounded-xl border border-gray-300 px-2.5 py-1.5 text-xs font-bold text-gray-600"
                        >
                          {t.cancel}
                        </button>
                      </div>
                    )}

                    {gmailTargetId === inv.id && (
                      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-indigo-200 bg-white p-2.5">
                        <input
                          type="email"
                          value={directGmail}
                          onChange={(e) => setDirectGmail(e.target.value)}
                          placeholder={t.staffNewGmailLabel}
                          className="flex-1 min-w-[200px] rounded-xl border border-gray-300 px-3 py-1.5 text-xs text-[#0D2B5C]"
                        />
                        <button
                          type="button"
                          disabled={actionLoading || !directGmail.trim().includes('@')}
                          onClick={async () => {
                            const res = await onChangeStaffGmailDirect({
                              oldInvite: inv,
                              newStaffEmail: directGmail.trim().toLowerCase(),
                              staffName: inv.staffName,
                              role: roleEnum,
                              permissions: perms,
                              status: inv.status,
                            });
                            if (!res.ok) {
                              setDirectFeedback({
                                id: inv.id,
                                ok: false,
                                text: res.error || 'Error',
                              });
                              return;
                            }
                            setGmailTargetId(null);
                            setDirectFeedback({
                              id: inv.id,
                              ok: true,
                              text: t.staffSavedMsg,
                            });
                          }}
                          className="rounded-xl bg-indigo-600 px-3 py-1.5 text-xs font-extrabold text-white disabled:opacity-50"
                        >
                          {t.save}
                        </button>
                        <button
                          type="button"
                          onClick={() => setGmailTargetId(null)}
                          className="rounded-xl border border-gray-300 px-2.5 py-1.5 text-xs font-bold text-gray-600"
                        >
                          {t.cancel}
                        </button>
                      </div>
                    )}

                    {directFeedback && directFeedback.id === inv.id && (
                      <p
                        className={`text-[11px] font-bold ${
                          directFeedback.ok ? 'text-emerald-700' : 'text-[#E02424]'
                        }`}
                      >
                        {directFeedback.text}
                      </p>
                    )}

                    <div className="flex flex-wrap gap-1">
                      {perms.map((p) => (
                        <span
                          key={p}
                          className="rounded-md bg-white px-2 py-0.5 text-[10px] font-semibold text-gray-600 border border-gray-200"
                        >
                          {permissionTitle(p, lang)}
                        </span>
                      ))}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Connected Devices Management Panel */}
      {subTab === 'devices' && (
        <div className="space-y-2.5">
          {devices.length === 0 ? (
            <div className="rounded-xl border border-dashed border-gray-300 p-5 text-center text-xs text-gray-500">
              {t.cloudNoDevicesMsg}
            </div>
          ) : (
            devices.map((dev) => {
              const isSelf = dev.deviceId === selfDeviceId;
              const isBlocked = dev.status === 'BLOCKED' || dev.status === 'REVOKED';
              return (
                <div
                  key={dev.id}
                  className={`rounded-2xl border p-3.5 space-y-2 ${
                    isBlocked
                      ? 'border-red-200 bg-red-50/40'
                      : isSelf
                        ? 'border-blue-200 bg-blue-50/40'
                        : 'border-gray-200 bg-gray-50/50'
                  }`}
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2">
                        {platformIcon(dev.platform)}
                        <span className="text-sm font-extrabold text-[#0D2B5C]">
                          {dev.deviceName}
                        </span>
                        {statusBadge(dev.status)}
                        {isSelf && (
                          <span className="rounded-full bg-[#FFC400] px-2 py-0.5 text-[10px] font-extrabold text-[#0D2B5C]">
                            {t.cloudThisDeviceBadge}
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-gray-600">
                        {dev.userName || dev.userEmail}{' '}
                        {dev.userEmail ? `(${dev.userEmail})` : ''} • {dev.role}
                      </p>
                      <p className="text-[11px] text-gray-400">
                        {dev.platform} {dev.appVersion ? `• v${dev.appVersion}` : ''}{' '}
                        {dev.lastActiveAtMs > 0
                          ? `• ${formatDateTime(dev.lastActiveAtMs, lang)}`
                          : ''}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => {
                          setRenamingId(dev.deviceId);
                          setRenameText(dev.deviceName);
                        }}
                        className="inline-flex items-center gap-1 rounded-lg border border-gray-300 bg-white px-2.5 py-1.5 text-[11px] font-bold text-[#0D2B5C] hover:bg-gray-50"
                      >
                        <Edit3 className="h-3 w-3" />
                        <span>{t.cloudRenameBtn}</span>
                      </button>

                      {!isSelf && (
                        <>
                          {isBlocked ? (
                            <button
                              type="button"
                              disabled={actionLoading}
                              onClick={() => void onUpdateDeviceStatus(dev.deviceId, 'ACTIVE')}
                              className="inline-flex items-center gap-1 rounded-lg bg-[#0E9F6E] px-2.5 py-1.5 text-[11px] font-extrabold text-white hover:bg-emerald-700 disabled:opacity-50"
                            >
                              <CheckCircle2 className="h-3 w-3" />
                              <span>{t.cloudAllowBtn}</span>
                            </button>
                          ) : (
                            <button
                              type="button"
                              disabled={actionLoading}
                              onClick={() => void onUpdateDeviceStatus(dev.deviceId, 'BLOCKED')}
                              className="inline-flex items-center gap-1 rounded-lg border border-red-200 bg-white px-2.5 py-1.5 text-[11px] font-bold text-[#E02424] hover:bg-red-50 disabled:opacity-50"
                            >
                              <ShieldBan className="h-3 w-3" />
                              <span>{t.cloudBlockBtn}</span>
                            </button>
                          )}

                          <button
                            type="button"
                            disabled={actionLoading}
                            onClick={() => void onRemoveDevice(dev.deviceId)}
                            className="inline-flex items-center gap-1 rounded-lg border border-gray-200 bg-white px-2 py-1.5 text-[11px] font-bold text-gray-500 hover:text-[#E02424] disabled:opacity-50"
                            title={t.cloudRemoveBtn}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </>
                      )}
                    </div>
                  </div>

                  {renamingId === dev.deviceId && (
                    <div className="flex items-center gap-2 pt-1">
                      <input
                        type="text"
                        value={renameText}
                        onChange={(e) => setRenameText(e.target.value)}
                        className="flex-1 rounded-xl border border-gray-300 bg-white px-3 py-1.5 text-xs text-[#0D2B5C]"
                      />
                      <button
                        type="button"
                        disabled={actionLoading || !renameText.trim()}
                        onClick={async () => {
                          await onRenameDevice(dev.deviceId, renameText);
                          setRenamingId(null);
                        }}
                        className="rounded-xl bg-[#1565C0] px-3 py-1.5 text-xs font-extrabold text-white disabled:opacity-50"
                      >
                        {t.save}
                      </button>
                      <button
                        type="button"
                        onClick={() => setRenamingId(null)}
                        className="rounded-xl border border-gray-300 bg-white px-2.5 py-1.5 text-xs font-bold text-gray-600"
                      >
                        {t.cancel}
                      </button>
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      )}
    </div>
  );
}
