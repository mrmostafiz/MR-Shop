import { useMemo, useState } from 'react';
import { BookOpen, Plus, Truck, Users } from 'lucide-react';
import { formatBdt, formatDateTime, localizeInvoiceCustomerName, type WebStrings } from '../i18n/strings';
import type { ShopAccount, ShopState } from '../types';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  onAddCustomer: (input: { name: string; phone: string; address: string }) => void;
  onCollectDue: (customerUuid: string, amount: number, method: string, notes: string) => void;
  onAddSupplier: (input: {
    name: string;
    phone: string;
    address: string;
    companyName: string;
    totalDue?: number;
  }) => void;
  onPaySupplier: (supplierUuid: string, amount: number, method: string, notes: string) => void;
  onAddCashManual: (entryType: 'OPENING' | 'CASH_IN' | 'CASH_OUT', amount: number, desc: string) => void;
}

export function AccountsPage({
  state,
  currentAccount,
  t,
  onAddCustomer,
  onCollectDue,
  onAddSupplier,
  onPaySupplier,
  onAddCashManual,
}: Props) {
  const canManageCustomers = hasPermission(currentAccount, 'MANAGE_CUSTOMERS');
  const canManagePayments = hasPermission(currentAccount, 'MANAGE_PAYMENTS');
  const [subTab, setSubTab] = useState<'customers' | 'suppliers' | 'cashbook'>('customers');

  const [custName, setCustName] = useState('');
  const [custPhone, setCustPhone] = useState('');
  const [custAddr, setCustAddr] = useState('');
  const [dueCustUuid, setDueCustUuid] = useState('');
  const [dueAmount, setDueAmount] = useState('');

  const [supName, setSupName] = useState('');
  const [supPhone, setSupPhone] = useState('');
  const [supCompany, setSupCompany] = useState('');
  const [supDueInit, setSupDueInit] = useState('');
  const [paySupUuid, setPaySupUuid] = useState('');
  const [paySupAmount, setPaySupAmount] = useState('');

  const [cashType, setCashType] = useState<'OPENING' | 'CASH_IN' | 'CASH_OUT'>('CASH_IN');
  const [cashAmount, setCashAmount] = useState('');
  const [cashDesc, setCashDesc] = useState('');

  const [visibleCustomers, setVisibleCustomers] = useState(60);
  const [visibleSuppliers, setVisibleSuppliers] = useState(60);

  const cashBalance = state.cashBook.length > 0 ? state.cashBook[0].balanceAfter : 0;
  const defaultDueCustUuid = useMemo(
    () => state.customers.find((c) => c.totalDue > 0)?.uuid || '',
    [state.customers]
  );

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap gap-2 rounded-2xl border border-gray-200 bg-white p-2 shadow-sm">
        <button
          onClick={() => setSubTab('customers')}
          className={`flex items-center gap-1.5 rounded-xl px-4 py-2 text-xs font-bold ${
            subTab === 'customers' ? 'bg-[#1565C0] text-white' : 'text-gray-700 hover:bg-gray-100'
          }`}
        >
          <Users className="h-4 w-4" />
          {t.customers}
        </button>
        <button
          onClick={() => setSubTab('suppliers')}
          className={`flex items-center gap-1.5 rounded-xl px-4 py-2 text-xs font-bold ${
            subTab === 'suppliers' ? 'bg-[#1565C0] text-white' : 'text-gray-700 hover:bg-gray-100'
          }`}
        >
          <Truck className="h-4 w-4" />
          {t.suppliers}
        </button>
        <button
          onClick={() => setSubTab('cashbook')}
          className={`flex items-center gap-1.5 rounded-xl px-4 py-2 text-xs font-bold ${
            subTab === 'cashbook' ? 'bg-[#1565C0] text-white' : 'text-gray-700 hover:bg-gray-100'
          }`}
        >
          <BookOpen className="h-4 w-4" />
          {t.cashBook} ({formatBdt(cashBalance)})
        </button>
      </div>

      {subTab === 'customers' && (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
          {(canManageCustomers || canManagePayments) && (
            <div className="space-y-4 lg:col-span-4">
              {canManageCustomers && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!custName.trim()) return;
                    onAddCustomer({ name: custName, phone: custPhone, address: custAddr });
                    setCustName('');
                    setCustPhone('');
                    setCustAddr('');
                  }}
                  className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm space-y-2.5 text-xs"
                >
                  <h3 className="font-extrabold text-[#0D2B5C]">{t.addCustomer}</h3>
                  <input
                    required
                    placeholder="Name *"
                    value={custName}
                    onChange={(e) => setCustName(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <input
                    placeholder="Phone"
                    value={custPhone}
                    onChange={(e) => setCustPhone(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <input
                    placeholder="Address"
                    value={custAddr}
                    onChange={(e) => setCustAddr(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <button
                    type="submit"
                    className="flex w-full items-center justify-center gap-1 rounded-xl bg-[#1565C0] py-2 font-bold text-white"
                  >
                    <Plus className="h-4 w-4" />
                    {t.addCustomer}
                  </button>
                </form>
              )}

              {canManagePayments && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    const target = dueCustUuid || defaultDueCustUuid;
                    const amt = Number(dueAmount) || 0;
                    if (!target || amt <= 0) return;
                    onCollectDue(target, amt, 'CASH', 'Due payment');
                    setDueAmount('');
                  }}
                  className="rounded-2xl border border-amber-200 bg-white p-4 shadow-sm space-y-2.5 text-xs"
                >
                  <h3 className="font-extrabold text-[#D97706]">{t.collectDue}</h3>
                  <select
                    value={dueCustUuid || defaultDueCustUuid}
                    onChange={(e) => setDueCustUuid(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  >
                    {state.customers.map((c) => (
                      <option key={c.uuid} value={c.uuid}>
                        {localizeInvoiceCustomerName(c.name, state.settings.language)} (Due: {formatBdt(c.totalDue)})
                      </option>
                    ))}
                  </select>
                  <input
                    type="number"
                    min={1}
                    step="any"
                    placeholder={t.amount}
                    value={dueAmount}
                    onChange={(e) => setDueAmount(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                  />
                  <button
                    type="submit"
                    className="w-full rounded-xl bg-[#D97706] py-2 font-bold text-white hover:bg-amber-700"
                  >
                    {t.collectDue}
                  </button>
                </form>
              )}
            </div>
          )}

          <div
            className={`rounded-2xl border border-gray-200 bg-white p-4 shadow-sm space-y-2.5 ${
              canManageCustomers || canManagePayments ? 'lg:col-span-8' : 'lg:col-span-12'
            }`}
          >
            {state.customers.slice(0, visibleCustomers).map((c) => (
              <div
                key={c.uuid}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-gray-100 bg-gray-50/70 px-4 py-3 text-xs"
              >
                <div>
                  <p className="font-bold text-[#0D2B5C]">
                    {localizeInvoiceCustomerName(c.name, state.settings.language)}
                  </p>
                  <p className="text-[11px] text-gray-500">
                    {[c.phone, c.address].filter(Boolean).join(' • ') || 'Walk-in / Default'}
                  </p>
                </div>
                <div className="text-right font-mono-num">
                  <p className="text-gray-700">Total: {formatBdt(c.totalPurchase)}</p>
                  <p className={`font-extrabold ${c.totalDue > 0 ? 'text-[#D97706]' : 'text-emerald-700'}`}>
                    Due: {formatBdt(c.totalDue)}
                  </p>
                </div>
              </div>
            ))}
            {state.customers.length > visibleCustomers && (
              <button
                type="button"
                onClick={() => setVisibleCustomers((n) => n + 60)}
                className="w-full rounded-xl border border-gray-200 bg-gray-50 py-2 text-xs font-bold text-[#1565C0] hover:bg-gray-100"
              >
                + {state.customers.length - visibleCustomers}
              </button>
            )}
          </div>
        </div>
      )}

      {subTab === 'suppliers' && (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
          {(canManageCustomers || canManagePayments) && (
            <div className="space-y-4 lg:col-span-4">
              {canManageCustomers && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!supName.trim()) return;
                    onAddSupplier({
                      name: supName,
                      phone: supPhone,
                      address: '',
                      companyName: supCompany,
                      totalDue: Number(supDueInit) || 0,
                    });
                    setSupName('');
                    setSupPhone('');
                    setSupCompany('');
                    setSupDueInit('');
                  }}
                  className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm space-y-2.5 text-xs"
                >
                  <h3 className="font-extrabold text-[#0D2B5C]">{t.addSupplier}</h3>
                  <input
                    required
                    placeholder="Supplier Name *"
                    value={supName}
                    onChange={(e) => setSupName(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <input
                    placeholder="Company"
                    value={supCompany}
                    onChange={(e) => setSupCompany(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <input
                    placeholder="Phone"
                    value={supPhone}
                    onChange={(e) => setSupPhone(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <input
                    type="number"
                    min={0}
                    placeholder="Opening Payable / Due (৳)"
                    value={supDueInit}
                    onChange={(e) => setSupDueInit(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                  />
                  <button type="submit" className="w-full rounded-xl bg-[#1565C0] py-2 font-bold text-white">
                    {t.addSupplier}
                  </button>
                </form>
              )}

              {canManagePayments && state.suppliers.length > 0 && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    const target = paySupUuid || state.suppliers[0].uuid;
                    const amt = Number(paySupAmount) || 0;
                    if (amt <= 0) return;
                    onPaySupplier(target, amt, 'CASH', 'Supplier payment');
                    setPaySupAmount('');
                  }}
                  className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm space-y-2.5 text-xs"
                >
                  <h3 className="font-extrabold text-[#0D2B5C]">{t.paySupplier}</h3>
                  <select
                    value={paySupUuid || state.suppliers[0].uuid}
                    onChange={(e) => setPaySupUuid(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2"
                  >
                    {state.suppliers.map((s) => (
                      <option key={s.uuid} value={s.uuid}>
                        {s.name} (Due: {formatBdt(s.totalDue)})
                      </option>
                    ))}
                  </select>
                  <input
                    type="number"
                    min={1}
                    placeholder={t.amount}
                    value={paySupAmount}
                    onChange={(e) => setPaySupAmount(e.target.value)}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                  />
                  <button type="submit" className="w-full rounded-xl bg-[#0D2B5C] py-2 font-bold text-white">
                    {t.paySupplier}
                  </button>
                </form>
              )}
            </div>
          )}

          <div
            className={`rounded-2xl border border-gray-200 bg-white p-4 shadow-sm space-y-2.5 ${
              canManageCustomers || canManagePayments ? 'lg:col-span-8' : 'lg:col-span-12'
            }`}
          >
            {state.suppliers.slice(0, visibleSuppliers).map((s) => (
              <div
                key={s.uuid}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-gray-100 bg-gray-50/70 px-4 py-3 text-xs"
              >
                <div>
                  <p className="font-bold text-[#0D2B5C]">{s.name}</p>
                  <p className="text-[11px] text-gray-500">
                    {[s.companyName, s.phone].filter(Boolean).join(' • ') || 'Supplier'}
                  </p>
                </div>
                <div className="text-right font-mono-num">
                  <p className="text-gray-700">Paid: {formatBdt(s.totalPaid)}</p>
                  <p className="font-extrabold text-[#E02424]">Payable: {formatBdt(s.totalDue)}</p>
                </div>
              </div>
            ))}
            {state.suppliers.length > visibleSuppliers && (
              <button
                type="button"
                onClick={() => setVisibleSuppliers((n) => n + 60)}
                className="w-full rounded-xl border border-gray-200 bg-gray-50 py-2 text-xs font-bold text-[#1565C0] hover:bg-gray-100"
              >
                + {state.suppliers.length - visibleSuppliers}
              </button>
            )}
            {state.suppliers.length === 0 && (
              <p className="py-8 text-center text-xs text-gray-500">No suppliers added yet.</p>
            )}
          </div>
        </div>
      )}

      {subTab === 'cashbook' && (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
          {canManagePayments && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const amt = Number(cashAmount) || 0;
                if (amt <= 0) return;
                onAddCashManual(cashType, amt, cashDesc || cashType);
                setCashAmount('');
                setCashDesc('');
              }}
              className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm lg:col-span-4 space-y-3 text-xs h-fit"
            >
              <h3 className="text-sm font-extrabold text-[#0D2B5C]">{t.cashBook}</h3>
              <select
                value={cashType}
                onChange={(e) => setCashType(e.target.value as 'OPENING' | 'CASH_IN' | 'CASH_OUT')}
                className="w-full rounded-xl border border-gray-300 px-3 py-2"
              >
                <option value="OPENING">{t.openingBalance}</option>
                <option value="CASH_IN">{t.cashIn}</option>
                <option value="CASH_OUT">{t.cashOut}</option>
              </select>
              <input
                type="number"
                min={1}
                step="any"
                placeholder={t.amount}
                value={cashAmount}
                onChange={(e) => setCashAmount(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
              />
              <input
                placeholder="Description"
                value={cashDesc}
                onChange={(e) => setCashDesc(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2"
              />
              <button type="submit" className="w-full rounded-xl bg-[#1565C0] py-2 font-bold text-white">
                {t.save}
              </button>
            </form>
          )}

          <div
            className={`rounded-2xl border border-gray-200 bg-white p-4 shadow-sm space-y-2 max-h-[520px] overflow-y-auto ${
              canManagePayments ? 'lg:col-span-8' : 'lg:col-span-12'
            }`}
          >
            {state.cashBook.slice(0, 80).map((entry) => (
              <div
                key={entry.uuid}
                className="flex items-center justify-between rounded-xl border border-gray-100 bg-gray-50/70 px-3.5 py-2.5 text-xs"
              >
                <div>
                  <p className="font-bold text-gray-900">{entry.description}</p>
                  <p className="text-[11px] text-gray-500">
                    {entry.sourceType} • {formatDateTime(entry.entryDate, state.settings.language)}
                  </p>
                </div>
                <div className="text-right font-mono-num">
                  <p
                    className={`font-extrabold ${
                      entry.entryType === 'CASH_OUT' ? 'text-[#E02424]' : 'text-[#0E9F6E]'
                    }`}
                  >
                    {entry.entryType === 'CASH_OUT' ? '-' : '+'}
                    {formatBdt(entry.amount)}
                  </p>
                  <p className="text-[11px] text-gray-500">Bal: {formatBdt(entry.balanceAfter)}</p>
                </div>
              </div>
            ))}
            {state.cashBook.length === 0 && (
              <p className="py-8 text-center text-xs text-gray-500">Cash book is empty.</p>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
