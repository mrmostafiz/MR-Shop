import { useEffect, useMemo, useState } from 'react';
import { Megaphone, Send, Trash2, X } from 'lucide-react';
import { formatDateTime, type WebStrings } from '../i18n/strings';
import type { LanguageCode, ShopAccount, ShopNoticeCloud } from '../types';

interface Props {
  notices: ShopNoticeCloud[];
  readNoticeUuids: string[];
  currentAccount: ShopAccount | null;
  lang: LanguageCode;
  t: WebStrings;
  onPublishNotice: (params: {
    title: string;
    message: string;
    targetRole: 'ALL' | 'MANAGER' | 'SALES_STAFF';
  }) => Promise<{ ok: boolean; error?: string }>;
  onDeleteNotice: (noticeUuid: string) => Promise<void>;
  onMarkVisibleRead: (noticeUuids: string[]) => void;
  onClose: () => void;
}

export function filterNoticesForAccount(
  notices: ShopNoticeCloud[],
  account: ShopAccount | null
): ShopNoticeCloud[] {
  const role = account?.role ?? 'CASHIER';
  if (role === 'ADMINISTRATOR') return notices;
  if (role === 'MANAGER') {
    return notices.filter((n) => n.targetRole === 'ALL' || n.targetRole === 'MANAGER');
  }
  return notices.filter((n) => n.targetRole === 'ALL' || n.targetRole === 'SALES_STAFF');
}

export function NoticeCenterModal({
  notices,
  readNoticeUuids,
  currentAccount,
  lang,
  t,
  onPublishNotice,
  onDeleteNotice,
  onMarkVisibleRead,
  onClose,
}: Props) {
  const isAdmin = currentAccount?.role === 'ADMINISTRATOR';
  const visibleNotices = useMemo(
    () => filterNoticesForAccount(notices, currentAccount),
    [notices, currentAccount]
  );
  const readSet = useMemo(() => new Set(readNoticeUuids), [readNoticeUuids]);
  const [unreadSnapshot] = useState<Set<string>>(
    () => new Set(visibleNotices.filter((n) => !readNoticeUuids.includes(n.noticeUuid)).map((n) => n.noticeUuid))
  );

  const [title, setTitle] = useState('');
  const [message, setMessage] = useState('');
  const [targetRole, setTargetRole] = useState<'ALL' | 'MANAGER' | 'SALES_STAFF'>('ALL');
  const [sending, setSending] = useState(false);
  const [statusMsg, setStatusMsg] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => {
    const unreadIds = visibleNotices
      .map((n) => n.noticeUuid)
      .filter((id) => !readSet.has(id));
    if (unreadIds.length > 0) {
      onMarkVisibleRead(unreadIds);
    }
  }, [visibleNotices, readSet, onMarkVisibleRead]);

  async function handlePublish(e: React.FormEvent) {
    e.preventDefault();
    if (!title.trim() || !message.trim()) return;
    setStatusMsg(null);
    setSending(true);
    try {
      const res = await onPublishNotice({
        title: title.trim(),
        message: message.trim(),
        targetRole,
      });
      if (!res.ok) {
        setStatusMsg({ ok: false, text: res.error || 'Failed to publish notice' });
      } else {
        setTitle('');
        setMessage('');
        setTargetRole('ALL');
        setStatusMsg({ ok: true, text: t.save });
      }
    } finally {
      setSending(false);
    }
  }

  function audienceBadgeLabel(target: ShopNoticeCloud['targetRole']): string {
    if (target === 'MANAGER') return t.noticeTargetManagers;
    if (target === 'SALES_STAFF') return t.noticeTargetSalesmen;
    return t.noticeTargetAll;
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="notice-center-title"
    >
      <div className="flex max-h-[85vh] w-full max-w-lg flex-col overflow-hidden rounded-2xl bg-white shadow-2xl">
        <div className="flex items-center justify-between border-b border-gray-100 bg-[#FFC400]/20 px-5 py-4">
          <div className="flex items-center gap-2">
            <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-[#FFC400] text-[#0D2B5C]">
              <Megaphone className="h-4 w-4" />
            </div>
            <h3 id="notice-center-title" className="text-sm font-extrabold text-[#0D2B5C]">
              {t.noticeCenterTitle}
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label={t.close}
            className="rounded-full p-1 text-gray-500 hover:bg-gray-100"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto p-5 text-xs">
          {isAdmin && (
            <form
              onSubmit={(e) => void handlePublish(e)}
              className="space-y-2.5 rounded-2xl border border-blue-200 bg-blue-50/50 p-4"
            >
              <div className="flex items-center gap-1.5 font-extrabold text-[#0D2B5C]">
                <Send className="h-3.5 w-3.5 text-[#1565C0]" />
                <span>{t.postNoticeTitle}</span>
              </div>

              <input
                type="text"
                required
                maxLength={120}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder={t.noticeTitleLabel}
                data-testid="notice-title-input"
                className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
              />

              <textarea
                required
                rows={3}
                maxLength={1000}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder={t.noticeMessageLabel}
                data-testid="notice-message-input"
                className="w-full rounded-xl border border-gray-300 bg-white px-3 py-2 text-xs text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
              />

              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <span className="font-bold text-gray-600">{t.noticeTargetRoleLabel}:</span>
                  <select
                    value={targetRole}
                    onChange={(e) =>
                      setTargetRole(
                        e.target.value === 'MANAGER'
                          ? 'MANAGER'
                          : e.target.value === 'SALES_STAFF'
                            ? 'SALES_STAFF'
                            : 'ALL'
                      )
                    }
                    className="rounded-xl border border-gray-300 bg-white px-2.5 py-1.5 text-xs font-bold text-[#0D2B5C]"
                  >
                    <option value="ALL">{t.noticeTargetAll}</option>
                    <option value="MANAGER">{t.noticeTargetManagers}</option>
                    <option value="SALES_STAFF">{t.noticeTargetSalesmen}</option>
                  </select>
                </div>

                <button
                  type="submit"
                  disabled={sending}
                  data-testid="notice-publish-btn"
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-4 py-2 text-xs font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
                >
                  <Send className="h-3.5 w-3.5" />
                  <span>{sending ? '...' : t.publishNoticeBtn}</span>
                </button>
              </div>

              {statusMsg && (
                <p
                  className={`font-semibold ${
                    statusMsg.ok ? 'text-emerald-700' : 'text-[#E02424]'
                  }`}
                >
                  {statusMsg.text}
                </p>
              )}
            </form>
          )}

          {visibleNotices.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-gray-300 py-8 text-center text-xs text-gray-500">
              {t.noNoticesMsg}
            </div>
          ) : (
            <div className="space-y-2.5">
              {visibleNotices.map((notice) => {
                const isUnread = unreadSnapshot.has(notice.noticeUuid);
                return (
                  <div
                    key={notice.noticeUuid}
                    className={`rounded-2xl border p-3.5 space-y-1.5 ${
                      isUnread
                        ? 'border-amber-300 bg-amber-50/70'
                        : 'border-gray-200 bg-gray-50/70'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <h4 className="text-sm font-extrabold text-[#0D2B5C]">{notice.title}</h4>
                          <span className="rounded-full bg-[#DCE8FF] px-2 py-0.5 text-[10px] font-bold text-[#1565C0]">
                            {audienceBadgeLabel(notice.targetRole)}
                          </span>
                        </div>
                      </div>
                      {isAdmin && (
                        <button
                          type="button"
                          onClick={() => void onDeleteNotice(notice.noticeUuid)}
                          aria-label={t.delete}
                          className="shrink-0 rounded-lg p-1.5 text-red-500 hover:bg-red-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                    <p className="whitespace-pre-wrap text-xs leading-relaxed text-gray-700">
                      {notice.message}
                    </p>
                    <p className="text-[10px] font-medium text-gray-400">
                      {notice.senderName || 'Admin'} • {formatDateTime(notice.createdAtMs, lang)}
                    </p>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        <div className="flex justify-end border-t border-gray-100 px-5 py-3">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-gray-300 px-4 py-1.5 text-xs font-bold text-gray-700 hover:bg-gray-50"
          >
            {t.close}
          </button>
        </div>
      </div>
    </div>
  );
}
