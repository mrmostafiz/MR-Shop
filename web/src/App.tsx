import { Suspense, lazy, useEffect, useMemo, useRef, useState } from 'react';
import {
  BarChart3,
  Bell,
  BookText,
  Boxes,
  ClipboardCheck,
  Languages,
  LayoutDashboard,
  LogOut,
  Megaphone,
  Package,
  Receipt,
  RefreshCw,
  Settings,
  ShieldAlert,
  ShoppingCart,
  Sparkles,
  Users,
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import {
  CloudAccessBlockedOverlay,
  GoogleShopConnectModal,
} from './components/GoogleShopConnectModal';
import { LockOverlay } from './components/LockOverlay';
import { LoginScreen } from './components/LoginScreen';
import { MandatoryPinSetupModal } from './components/MandatoryPinSetupModal';
import { NoticeCenterModal, filterNoticesForAccount } from './components/NoticeCenterModal';
import { SidebarAiAssistant } from './components/SidebarAiAssistant';
import { evaluateInventoryAlerts } from './utils/inventoryAlerts';
import { hasPermission } from './utils/rolePermissions';
import { getStrings } from './i18n/strings';
import { DashboardPage } from './pages/DashboardPage';
import { PosPage } from './pages/PosPage';
import { useShopStore } from './state/useShopStore';
import type { NavTab } from './types';

const ProductsPage = lazy(() =>
  import('./pages/ProductsPage').then((m) => ({ default: m.ProductsPage }))
);
const StockPage = lazy(() => import('./pages/StockPage').then((m) => ({ default: m.StockPage })));
const AccountsPage = lazy(() =>
  import('./pages/AccountsPage').then((m) => ({ default: m.AccountsPage }))
);
const TallyKhataPage = lazy(() =>
  import('./pages/TallyKhataPage').then((m) => ({ default: m.TallyKhataPage }))
);
const ExpensesPage = lazy(() =>
  import('./pages/ExpensesPage').then((m) => ({ default: m.ExpensesPage }))
);
const ReportsPage = lazy(() =>
  import('./pages/ReportsPage').then((m) => ({ default: m.ReportsPage }))
);
const AuditPage = lazy(() =>
  import('./pages/AuditPage').then((m) => ({ default: m.AuditPage }))
);
const SettingsPage = lazy(() =>
  import('./pages/SettingsPage').then((m) => ({ default: m.SettingsPage }))
);

export function App() {
  const store = useShopStore();
  const [activeTab, setActiveTab] = useState<NavTab>('dashboard');
  const [locked, setLocked] = useState(false);
  const [alertsModalOpen, setAlertsModalOpen] = useState(false);
  const [noticeModalOpen, setNoticeModalOpen] = useState(false);
  const [aiModalOpen, setAiModalOpen] = useState(false);
  const [stockFocusProductUuid, setStockFocusProductUuid] = useState<string | undefined>(undefined);
  const [stockFocusLowOnly, setStockFocusLowOnly] = useState(false);
  const [pwBannerDismissed, setPwBannerDismissed] = useState(false);
  const bootLockCheckedRef = useRef(false);

  function navigateTo(tab: NavTab, focusProductUuid?: string, showLowStock?: boolean) {
    setStockFocusProductUuid(focusProductUuid);
    setStockFocusLowOnly(Boolean(showLowStock));
    setActiveTab(tab);
  }

  useEffect(() => {
    if (!store.loaded) return;
    if (!bootLockCheckedRef.current) {
      bootLockCheckedRef.current = true;
      const acctPin = store.currentAccount?.pinHash || store.state.settings.pinHash;
      if (store.currentAccount && store.state.settings.pinEnabled && acctPin) {
        setLocked(true);
      }
    }
  }, [
    store.loaded,
    store.currentAccount,
    store.state.settings.pinEnabled,
    store.state.settings.pinHash,
  ]);

  useEffect(() => {
    if (!store.currentAccount) {
      setLocked(false);
    }
  }, [store.currentAccount]);

  const lang = store.state.settings.language;
  const t = getStrings(lang);
  const alertSummary = useMemo(
    () => evaluateInventoryAlerts(store.state.products, store.state.settings),
    [store.state.products, store.state.settings]
  );

  const visibleNotices = useMemo(
    () => filterNoticesForAccount(store.state.notices ?? [], store.currentAccount),
    [store.state.notices, store.currentAccount]
  );
  const unreadNoticeCount = useMemo(() => {
    const readSet = new Set(store.state.readNoticeUuids ?? []);
    return visibleNotices.filter((n) => !readSet.has(n.noticeUuid)).length;
  }, [visibleNotices, store.state.readNoticeUuids]);

  const navItems = useMemo(() => {
    const acct = store.currentAccount;
    const all: Array<{
      id: NavTab;
      label: string;
      icon: React.ComponentType<{ className?: string }>;
      visible: boolean;
    }> = [
      { id: 'dashboard', label: t.navDashboard, icon: LayoutDashboard, visible: true },
      {
        id: 'pos',
        label: t.navPos,
        icon: ShoppingCart,
        visible: hasPermission(acct, 'CREATE_SALES') || hasPermission(acct, 'VIEW_ALL_SALES'),
      },
      {
        id: 'products',
        label: t.navProducts,
        icon: Package,
        visible: hasPermission(acct, 'VIEW_PRODUCTS') || hasPermission(acct, 'MANAGE_PRODUCTS'),
      },
      {
        id: 'stock',
        label: t.navStock,
        icon: Boxes,
        visible: hasPermission(acct, 'VIEW_PRODUCTS') || hasPermission(acct, 'MANAGE_STOCK'),
      },
      {
        id: 'accounts',
        label: t.navAccounts,
        icon: Users,
        visible: hasPermission(acct, 'MANAGE_CUSTOMERS') || hasPermission(acct, 'MANAGE_PAYMENTS'),
      },
      { id: 'tally', label: t.navTallyKhata, icon: BookText, visible: true },
      {
        id: 'expenses',
        label: t.navExpenses,
        icon: Receipt,
        visible: hasPermission(acct, 'MANAGE_EXPENSES') || hasPermission(acct, 'VIEW_REPORTS'),
      },
      {
        id: 'reports',
        label: t.navReports,
        icon: BarChart3,
        visible: hasPermission(acct, 'VIEW_REPORTS'),
      },
      {
        id: 'audit',
        label: t.navAudit,
        icon: ClipboardCheck,
        visible: hasPermission(acct, 'VIEW_REPORTS'),
      },
      { id: 'settings', label: t.navSettings, icon: Settings, visible: true },
    ];
    return all.filter((item) => item.visible);
  }, [store.currentAccount, t]);

  useEffect(() => {
    if (store.currentAccount && !navItems.some((n) => n.id === activeTab)) {
      setActiveTab('dashboard');
    }
  }, [store.currentAccount, navItems, activeTab]);

  if (!store.loaded) {
    return (
      <div className="min-h-screen flex flex-col items-center justify-center bg-[#FFC400] px-4 text-center">
        <div className="flex h-20 w-20 items-center justify-center rounded-3xl bg-white p-2 shadow-xl">
          <img src="/icon.svg" alt="MR Shop" className="h-full w-full object-contain" />
        </div>
        <h1 className="mt-4 text-2xl font-extrabold text-[#0D2B5C]">{t.appName}</h1>
        <p className="mt-1 text-xs font-semibold text-[#0D2B5C]/75">{t.tagline}</p>
      </div>
    );
  }

  if (!store.currentAccount) {
    return (
      <>
        <LoginScreen
          shopName={store.state.settings.shopName}
          shopLogoData={store.state.settings.shopLogoData}
          language={lang}
          isOnline={store.isOnline}
          accounts={store.state.accounts ?? []}
          t={t}
          onToggleLanguage={() => store.updateSettings({ language: lang === 'bn' ? 'en' : 'bn' })}
          onLoginPassword={store.loginWithPassword}
          onLoginPin={store.loginWithPin}
          onGoogleLogin={store.loginWithGoogle}
          onVerifyGmailForForgotPin={store.verifyGmailForForgotPin}
          onResetPinAfterGmailVerify={store.resetPinAfterGmailVerify}
        />
        {store.cloudSetupState && (
          <GoogleShopConnectModal
            setupState={store.cloudSetupState}
            lang={lang}
            t={t}
            lookupLoading={store.cloudLookupLoading}
            actionLoading={store.accessActionLoading}
            canDismiss={false}
            onStartOwnShop={store.startOwnCloudShop}
            onLookupShop={store.lookupCloudShop}
            onSendJoinRequest={store.sendStaffJoinRequest}
            onRefreshStatus={store.refreshCloudAccessStatus}
            onCancelPending={store.cancelPendingCloudRequest}
            onSignOutCloud={store.signOutCloud}
          />
        )}
      </>
    );
  }

  const activePinHash = store.currentAccount.pinHash || store.state.settings.pinHash;
  const needsMandatoryPin =
    !store.isCloudAccessBlocked &&
    !store.cloudSetupState &&
    !store.currentAccount.mustChangePassword &&
    store.currentAccount.pinHash.trim().length === 0;

  return (
    <div className="min-h-screen bg-[#F6F7FA] pb-20 lg:pb-6">
      {/* Bright Yellow MR Shop Header */}
      <header className="no-print sticky top-0 z-30 border-b border-[#E5AE00] bg-[#FFC400] shadow-sm">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-4 py-3">
          <div className="flex items-center gap-3">
            <img src="/icon.svg" alt="MR Shop" className="h-9 w-9 rounded-xl shadow-sm" />
            <div>
              <h1 className="text-base font-extrabold leading-tight text-[#0D2B5C]">
                {store.state.settings.shopName}
              </h1>
              <p className="text-[11px] font-medium text-[#0D2B5C]/80">{t.tagline}</p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <span
              className={`hidden sm:inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-bold ${
                store.isOnline ? 'bg-white/90 text-[#0E9F6E]' : 'bg-red-100 text-[#E02424]'
              }`}
            >
              {store.isOnline ? <Wifi className="h-3.5 w-3.5" /> : <WifiOff className="h-3.5 w-3.5" />}
              {store.isOnline ? t.online : t.offline}
              {store.pendingSyncCount > 0 && ` (${store.pendingSyncCount})`}
            </span>

            <button
              onClick={store.syncAllNow}
              disabled={store.syncing || !store.isOnline}
              className="inline-flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-3 py-1.5 text-xs font-bold text-white shadow-sm hover:bg-[#0D2B5C] disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${store.syncing ? 'animate-spin' : ''}`} />
              <span className="hidden sm:inline">{t.syncNow}</span>
            </button>

            <button
              onClick={() => store.updateSettings({ language: lang === 'bn' ? 'en' : 'bn' })}
              className="inline-flex items-center gap-1 rounded-xl bg-white/90 px-2.5 py-1.5 text-xs font-extrabold text-[#0D2B5C] hover:bg-white"
              title="Switch Language"
            >
              <Languages className="h-3.5 w-3.5" />
              {lang === 'bn' ? 'EN' : 'বাংলা'}
            </button>

            <button
              onClick={() => setAiModalOpen(true)}
              aria-label={t.aiAssistantTitle}
              title={t.aiAssistantTitle}
              className="inline-flex items-center gap-1 rounded-xl bg-[#0D2B5C] px-2.5 py-1.5 text-xs font-extrabold text-[#FFC400] hover:bg-[#1565C0]"
            >
              <Sparkles className="h-3.5 w-3.5" />
              <span>AI</span>
            </button>

            <button
              type="button"
              onClick={() => setNoticeModalOpen(true)}
              aria-label={t.noticeCenterTitle}
              title={t.noticeCenterTitle}
              data-testid="header-notice-button"
              className="relative inline-flex items-center justify-center rounded-xl bg-white/90 p-1.5 text-[#0D2B5C] hover:bg-white"
            >
              <Megaphone className="h-4 w-4" />
              {unreadNoticeCount > 0 && (
                <span className="absolute -right-1.5 -top-1.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-[#1565C0] px-1 text-[10px] font-extrabold text-white">
                  {unreadNoticeCount}
                </span>
              )}
            </button>

            <button
              onClick={() => setAlertsModalOpen(true)}
              aria-label={t.notificationsTitle}
              className="relative inline-flex items-center justify-center rounded-xl bg-white/90 p-1.5 text-[#0D2B5C] hover:bg-white"
            >
              <Bell className="h-4 w-4" />
              {store.state.settings.notifyLowStock !== false && alertSummary.items.length > 0 && (
                <span className="absolute -right-1.5 -top-1.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-[#E02424] px-1 text-[10px] font-extrabold text-white">
                  {alertSummary.items.length}
                </span>
              )}
            </button>

            <button
              type="button"
              onClick={store.logoutAccount}
              aria-label={t.logoutAccountLabel}
              title={`${store.currentAccount.fullName} — ${t.logoutAccountLabel}`}
              className="inline-flex items-center gap-1 rounded-xl bg-white/90 px-2.5 py-1.5 text-xs font-bold text-[#0D2B5C] hover:bg-red-50 hover:text-[#E02424]"
            >
              <span className="hidden md:inline max-w-[100px] truncate">
                {store.currentAccount.username}
              </span>
              <LogOut className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </header>

      {store.currentAccount.mustChangePassword && !pwBannerDismissed && (
        <div className="no-print border-b border-amber-200 bg-amber-50 px-4 py-2 text-xs">
          <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2 font-semibold text-amber-900">
              <ShieldAlert className="h-4 w-4 shrink-0 text-[#D97706]" />
              <span>{t.defaultPasswordWarningBanner}</span>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => navigateTo('settings')}
                className="rounded-lg bg-[#FFC400] px-2.5 py-1 font-extrabold text-[#0D2B5C] hover:bg-[#E5AE00]"
              >
                {t.changeNowLabel}
              </button>
              <button
                type="button"
                onClick={() => setPwBannerDismissed(true)}
                aria-label={t.dismissWarning}
                className="rounded-lg p-1 text-amber-800 hover:bg-amber-100"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        </div>
      )}

      <div className="mx-auto flex max-w-7xl gap-5 px-4 pt-5">
        {/* Desktop Sidebar */}
        <aside className="no-print hidden w-64 shrink-0 lg:block">
          <div className="sticky top-20 space-y-3">
            <nav className="space-y-1 rounded-2xl border border-gray-200 bg-white p-2.5 shadow-sm">
              {navItems.map((item) => {
                const Icon = item.icon;
                const active = activeTab === item.id;
                return (
                  <button
                    key={item.id}
                    onClick={() => navigateTo(item.id)}
                    className={`flex w-full items-center gap-2.5 rounded-xl px-3.5 py-2.5 text-left text-xs font-bold transition ${
                      active
                        ? 'bg-[#1565C0] text-white shadow-sm'
                        : 'text-gray-700 hover:bg-gray-100'
                    }`}
                  >
                    <Icon className="h-4 w-4 shrink-0" />
                    <span>{item.label}</span>
                  </button>
                );
              })}
            </nav>

            <SidebarAiAssistant
              state={store.state}
              currentAccount={store.currentAccount}
              t={t}
              modalOpen={aiModalOpen}
              onOpenModal={() => setAiModalOpen(true)}
              onCloseModal={() => setAiModalOpen(false)}
            />
          </div>
        </aside>

        {/* Main Content */}
        <main className="min-w-0 flex-1">
          <Suspense
            fallback={
              <div className="rounded-2xl border border-gray-200 bg-white p-8 text-center text-xs font-semibold text-gray-500">
                ...
              </div>
            }
          >
            {activeTab === 'dashboard' && (
              <DashboardPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                onNavigate={navigateTo}
                onOpenAi={() => setAiModalOpen(true)}
                onDismissLowStockBanner={(sig) =>
                  store.updateSettings({ dismissedLowStockSignature: sig })
                }
                onUpdateThresholdSettings={store.updateInventoryThresholdSettings}
              />
            )}
            {activeTab === 'pos' && (
              <PosPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                onSetInvoiceLanguage={store.setInvoiceLanguage}
                onCompleteSale={store.completeSale}
              />
            )}
            {activeTab === 'products' && (
              <ProductsPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                onSaveProduct={store.upsertProduct}
                onDeleteProduct={store.deleteProduct}
              />
            )}
            {activeTab === 'stock' && (
              <StockPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                focusProductUuid={stockFocusProductUuid}
                initialLowStockOnly={stockFocusLowOnly}
                onConsumedFocus={() => {
                  setStockFocusProductUuid(undefined);
                  setStockFocusLowOnly(false);
                }}
                onAdjustStock={store.adjustStock}
              />
            )}
            {activeTab === 'accounts' && (
              <AccountsPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                onAddCustomer={store.addCustomer}
                onCollectDue={store.collectCustomerDue}
                onAddSupplier={store.addSupplier}
                onPaySupplier={store.paySupplier}
                onAddCashManual={store.addCashBookManual}
              />
            )}
            {activeTab === 'tally' && (
              <TallyKhataPage
                state={store.state}
                t={t}
                onUpsertPerson={store.upsertTallyPerson}
                onDeletePerson={store.deleteTallyPerson}
                onAddEntry={store.addTallyEntry}
                onDeleteEntry={store.deleteTallyEntry}
              />
            )}
            {activeTab === 'expenses' && (
              <ExpensesPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                onAddExpense={store.addExpense}
                onDeleteExpense={store.deleteExpense}
              />
            )}
            {activeTab === 'reports' && (
              <ReportsPage state={store.state} currentAccount={store.currentAccount} t={t} />
            )}
            {activeTab === 'audit' && (
              <AuditPage
                state={store.state}
                currentAccount={store.currentAccount}
                t={t}
                driveSyncing={store.driveSyncing}
                isOnline={store.isOnline}
                onSyncMonthlyDriveNow={store.syncMonthlyDriveNow}
              />
            )}
            {activeTab === 'settings' && (
              <SettingsPage
                state={store.state}
                t={t}
                firebaseUser={store.firebaseUser}
                currentAccount={store.currentAccount}
                pendingCount={store.pendingSyncCount}
                syncing={store.syncing}
                syncNotice={store.syncNotice}
                isOwnerSession={store.isOwnerSession}
                effectiveOwnerUid={store.effectiveOwnerUid}
                ownerStaffInvites={store.ownerStaffInvites}
                ownerDevices={store.ownerDevices}
                accessActionLoading={store.accessActionLoading}
                onConnectCloudGoogle={store.connectCloudGoogle}
                onOpenShopSetupModal={store.openShopSetupModal}
                onSignOutCloud={store.signOutCloud}
                onDisconnectAdminShop={store.disconnectAdminShop}
                onInviteOrApproveStaff={store.inviteOrApproveStaff}
                onRemoveStaffAccess={store.removeStaffAccess}
                onUpdateDeviceStatus={store.updateDeviceStatus}
                onRenameDevice={store.renameDevice}
                onRemoveDevice={store.removeDevice}
                onUpdateSettings={store.updateSettings}
                onSaveShopProfile={store.saveShopProfile}
                onUpdateThresholdSettings={store.updateInventoryThresholdSettings}
                onSyncAll={store.syncAllNow}
                onPullCloud={store.pullCloudOnly}
                onRestoreState={store.restoreState}
                onLockNow={() => setLocked(true)}
                onLogoutAccount={store.logoutAccount}
                onChangeOwnPin={store.changeOwnPin}
                onVerifyGmailForForgotPin={store.verifyGmailForForgotPin}
                onResetPinAfterGmailVerify={store.resetPinAfterGmailVerify}
                onRegisterBiometric={store.registerBiometric}
                onToggleBiometricLock={store.toggleBiometricLock}
                onUpdateStaffPinDirect={store.updateStaffPinDirect}
                onChangeStaffGmailDirect={store.changeStaffGmailDirect}
                onSaveStaffAccount={store.saveStaffAccount}
                onDeleteStaffAccount={store.deleteStaffAccount}
              />
            )}
          </Suspense>
        </main>
      </div>

      {/* Mobile Bottom Navigation */}
      <nav className="no-print fixed inset-x-0 bottom-0 z-30 flex items-center justify-around overflow-x-auto border-t border-gray-200 bg-white px-1 py-1.5 shadow-lg lg:hidden">
        {navItems.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              onClick={() => navigateTo(item.id)}
              className={`flex min-w-[56px] flex-col items-center gap-0.5 rounded-xl px-2 py-1 text-[10px] font-bold ${
                active ? 'text-[#1565C0]' : 'text-gray-500'
              }`}
            >
              <Icon className="h-4 w-4" />
              <span className="truncate max-w-[64px]">{item.label}</span>
            </button>
          );
        })}
      </nav>

      {alertsModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="max-h-[80vh] w-full max-w-md overflow-hidden rounded-2xl bg-white shadow-2xl flex flex-col">
            <div className="flex items-center justify-between border-b border-gray-100 px-5 py-4">
              <div className="flex items-center gap-2">
                <Bell className="h-4 w-4 text-[#1565C0]" />
                <h3 className="text-sm font-extrabold text-[#0D2B5C]">{t.notificationsTitle}</h3>
              </div>
              <button
                onClick={() => setAlertsModalOpen(false)}
                className="rounded-full p-1 text-gray-500 hover:bg-gray-100"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="flex-1 space-y-2.5 overflow-y-auto p-5 text-xs">
              <p className="font-bold text-[#1565C0]">{t.activeThresholdAlertsHeader}</p>
              {alertSummary.items.length === 0 ? (
                <p className="rounded-xl bg-emerald-50 p-3 text-emerald-800">{t.noLowStock}</p>
              ) : (
                alertSummary.items.map((item) => (
                  <button
                    key={item.product.uuid}
                    onClick={() => {
                      setAlertsModalOpen(false);
                      navigateTo('stock', item.product.uuid, true);
                    }}
                    className={`flex w-full items-center justify-between rounded-xl border p-3 text-left ${
                      item.isOutOfStock
                        ? 'border-red-200 bg-red-50/70'
                        : 'border-amber-200 bg-amber-50/70'
                    }`}
                  >
                    <div className="min-w-0 pr-2">
                      <p className="truncate font-bold text-[#0D2B5C]">{item.product.name}</p>
                      <p className="text-[11px] text-gray-600">
                        {t.stock}: {item.product.currentStock} / {t.minAlert}: {item.effectiveThreshold}
                      </p>
                    </div>
                    <span
                      className={`shrink-0 rounded-lg px-2 py-0.5 font-mono-num font-bold text-white ${
                        item.isOutOfStock ? 'bg-[#E02424]' : 'bg-[#D97706]'
                      }`}
                    >
                      {item.isOutOfStock ? t.outOfStockBadge : t.lowStockBadge}
                    </span>
                  </button>
                ))
              )}
            </div>
            <div className="flex justify-end border-t border-gray-100 px-5 py-3">
              <button
                onClick={() => setAlertsModalOpen(false)}
                className="rounded-xl border border-gray-300 px-4 py-1.5 text-xs font-bold text-gray-700"
              >
                {t.close}
              </button>
            </div>
          </div>
        </div>
      )}

      {noticeModalOpen && (
        <NoticeCenterModal
          notices={store.state.notices ?? []}
          readNoticeUuids={store.state.readNoticeUuids ?? []}
          currentAccount={store.currentAccount}
          lang={lang}
          t={t}
          onPublishNotice={store.publishNotice}
          onDeleteNotice={store.deleteNotice}
          onMarkVisibleRead={store.markVisibleNoticesRead}
          onClose={() => setNoticeModalOpen(false)}
        />
      )}

      {store.cloudSetupState && (
        <GoogleShopConnectModal
          setupState={store.cloudSetupState}
          lang={lang}
          t={t}
          lookupLoading={store.cloudLookupLoading}
          actionLoading={store.accessActionLoading}
          canDismiss={true}
          onDismiss={store.dismissShopSetupModal}
          onStartOwnShop={store.startOwnCloudShop}
          onLookupShop={store.lookupCloudShop}
          onSendJoinRequest={store.sendStaffJoinRequest}
          onRefreshStatus={store.refreshCloudAccessStatus}
          onCancelPending={store.cancelPendingCloudRequest}
          onSignOutCloud={store.signOutCloud}
        />
      )}

      {store.isCloudAccessBlocked && (
        <CloudAccessBlockedOverlay
          status={store.cloudDeviceStatus}
          t={t}
          actionLoading={store.accessActionLoading}
          onRefreshStatus={store.refreshCloudAccessStatus}
          onDisconnectShop={store.disconnectAdminShop}
          onSignOutCloud={store.signOutCloud}
        />
      )}

      {needsMandatoryPin && (
        <MandatoryPinSetupModal
          accountName={store.currentAccount.fullName || store.currentAccount.username}
          accountEmail={store.currentAccount.email}
          t={t}
          onComplete={store.completeMandatoryPinSetup}
        />
      )}

      {locked && activePinHash && (
        <LockOverlay
          pinHash={activePinHash}
          shopName={store.state.settings.shopName}
          accountEmail={
            store.currentAccount.email ||
            (store.currentAccount.role === 'ADMINISTRATOR'
              ? store.state.settings.shopOwnerEmail || store.state.settings.firebaseConnectedEmail
              : '')
          }
          accountBiometricCredentialId={store.currentAccount.biometricCredentialId}
          biometricEnabled={store.state.settings.biometricLoginEnabled}
          t={t}
          onUnlock={() => setLocked(false)}
          onVerifyGmailForForgotPin={store.verifyGmailForForgotPin}
          onResetPinAfterGmailVerify={store.resetPinAfterGmailVerify}
        />
      )}
    </div>
  );
}
export default App;
