import { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  BarChart3,
  Boxes,
  Languages,
  LayoutDashboard,
  Package,
  Receipt,
  RefreshCw,
  Settings,
  ShoppingCart,
  Users,
  Wifi,
  WifiOff,
} from 'lucide-react';
import { LockOverlay } from './components/LockOverlay';
import { getStrings } from './i18n/strings';
import { AccountsPage } from './pages/AccountsPage';
import { DashboardPage } from './pages/DashboardPage';
import { ExpensesPage } from './pages/ExpensesPage';
import { PosPage } from './pages/PosPage';
import { ProductsPage } from './pages/ProductsPage';
import { ReportsPage } from './pages/ReportsPage';
import { SettingsPage } from './pages/SettingsPage';
import { StockPage } from './pages/StockPage';
import { useShopStore } from './state/useShopStore';
import { subscribeFirebaseAuth } from './sync/firebase';
import type { NavTab } from './types';

export function App() {
  const store = useShopStore();
  const [activeTab, setActiveTab] = useState<NavTab>('dashboard');
  const [firebaseUser, setFirebaseUser] = useState<User | null>(null);
  const [locked, setLocked] = useState(false);

  useEffect(() => {
    return subscribeFirebaseAuth((user) => setFirebaseUser(user));
  }, []);

  useEffect(() => {
    if (store.loaded && firebaseUser && store.isOnline) {
      store.syncAllNow();
    }
  }, [store.loaded, firebaseUser?.uid]);

  useEffect(() => {
    if (store.loaded && store.state.settings.pinEnabled && store.state.settings.pinHash) {
      setLocked(true);
    }
  }, [store.loaded]);

  const lang = store.state.settings.language;
  const t = getStrings(lang);

  const navItems: Array<{ id: NavTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
    { id: 'dashboard', label: t.navDashboard, icon: LayoutDashboard },
    { id: 'pos', label: t.navPos, icon: ShoppingCart },
    { id: 'products', label: t.navProducts, icon: Package },
    { id: 'stock', label: t.navStock, icon: Boxes },
    { id: 'accounts', label: t.navAccounts, icon: Users },
    { id: 'expenses', label: t.navExpenses, icon: Receipt },
    { id: 'reports', label: t.navReports, icon: BarChart3 },
    { id: 'settings', label: t.navSettings, icon: Settings },
  ];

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
          </div>
        </div>
      </header>

      <div className="mx-auto flex max-w-7xl gap-5 px-4 pt-5">
        {/* Desktop Sidebar */}
        <aside className="no-print hidden w-60 shrink-0 lg:block">
          <nav className="sticky top-20 space-y-1 rounded-2xl border border-gray-200 bg-white p-2.5 shadow-sm">
            {navItems.map((item) => {
              const Icon = item.icon;
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => setActiveTab(item.id)}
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
        </aside>

        {/* Main Content */}
        <main className="min-w-0 flex-1">
          {activeTab === 'dashboard' && (
            <DashboardPage state={store.state} t={t} onNavigate={setActiveTab} />
          )}
          {activeTab === 'pos' && (
            <PosPage state={store.state} t={t} onCompleteSale={store.completeSale} />
          )}
          {activeTab === 'products' && (
            <ProductsPage
              state={store.state}
              t={t}
              onSaveProduct={store.upsertProduct}
              onDeleteProduct={store.deleteProduct}
            />
          )}
          {activeTab === 'stock' && (
            <StockPage state={store.state} t={t} onAdjustStock={store.adjustStock} />
          )}
          {activeTab === 'accounts' && (
            <AccountsPage
              state={store.state}
              t={t}
              onAddCustomer={store.addCustomer}
              onCollectDue={store.collectCustomerDue}
              onAddSupplier={store.addSupplier}
              onPaySupplier={store.paySupplier}
              onAddCashManual={store.addCashBookManual}
            />
          )}
          {activeTab === 'expenses' && (
            <ExpensesPage
              state={store.state}
              t={t}
              onAddExpense={store.addExpense}
              onDeleteExpense={store.deleteExpense}
            />
          )}
          {activeTab === 'reports' && <ReportsPage state={store.state} t={t} />}
          {activeTab === 'settings' && (
            <SettingsPage
              state={store.state}
              t={t}
              firebaseUser={firebaseUser}
              pendingCount={store.pendingSyncCount}
              syncing={store.syncing}
              syncNotice={store.syncNotice}
              onUpdateSettings={store.updateSettings}
              onSyncAll={store.syncAllNow}
              onPullCloud={store.pullCloudOnly}
              onRestoreState={store.restoreState}
              onLockNow={() => setLocked(true)}
            />
          )}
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
              onClick={() => setActiveTab(item.id)}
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

      {locked && store.state.settings.pinEnabled && store.state.settings.pinHash && (
        <LockOverlay
          pinHash={store.state.settings.pinHash}
          shopName={store.state.settings.shopName}
          enterPinLabel={t.enterPin}
          unlockLabel={t.unlock}
          onUnlock={() => setLocked(false)}
        />
      )}
    </div>
  );
}
export default App;
