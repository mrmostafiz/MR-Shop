import { useMemo, useState } from 'react';
import { Receipt, Trash2 } from 'lucide-react';
import { formatBdt, formatDateTime, localizePaymentMethod, type WebStrings } from '../i18n/strings';
import type { ShopAccount, ShopState } from '../types';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  onAddExpense: (input: {
    title: string;
    category: string;
    amount: number;
    paymentMethod: string;
    description: string;
  }) => void;
  onDeleteExpense: (uuid: string) => void;
}

const CATEGORIES = ['Shop Rent', 'Electricity', 'Staff Salary', 'Transport', 'Maintenance', 'Tea/Snacks', 'Other'];

export function ExpensesPage({ state, currentAccount, t, onAddExpense, onDeleteExpense }: Props) {
  const canManageExpenses = hasPermission(currentAccount, 'MANAGE_EXPENSES');
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState(CATEGORIES[0]);
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState('CASH');
  const [description, setDescription] = useState('');
  const [visibleLimit, setVisibleLimit] = useState(60);

  const totalExpenses = useMemo(
    () => state.expenses.reduce((sum, e) => sum + e.amount, 0),
    [state.expenses]
  );
  const visibleExpenses = useMemo(
    () => state.expenses.slice(0, visibleLimit),
    [state.expenses, visibleLimit]
  );

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const val = Number(amount) || 0;
    if (!title.trim() || val <= 0) return;
    onAddExpense({
      title,
      category,
      amount: val,
      paymentMethod: method,
      description,
    });
    setTitle('');
    setAmount('');
    setDescription('');
  }

  return (
    <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
      {canManageExpenses && (
        <form
          onSubmit={handleSubmit}
          className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm lg:col-span-4 space-y-3 text-xs h-fit"
        >
        <div className="flex items-center justify-between border-b border-gray-100 pb-3">
          <div className="flex items-center gap-2">
            <Receipt className="h-5 w-5 text-[#E02424]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.addExpense}</h2>
          </div>
          <span className="font-mono-num font-bold text-[#E02424]">{formatBdt(totalExpenses)}</span>
        </div>

        <div>
          <label className="mb-1 block font-semibold text-gray-700">{t.expenseTitle} *</label>
          <input
            required
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
        </div>

        <div>
          <label className="mb-1 block font-semibold text-gray-700">{t.category}</label>
          <select
            value={category}
            onChange={(e) => setCategory(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          >
            {CATEGORIES.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </div>

        <div className="grid grid-cols-2 gap-2">
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.amount} *</label>
            <input
              required
              type="number"
              min={1}
              step="any"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.paymentMethod}</label>
            <select
              value={method}
              onChange={(e) => setMethod(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            >
              <option value="CASH">{localizePaymentMethod('CASH', '', state.settings.language)}</option>
              <option value="BKASH">{localizePaymentMethod('BKASH', '', state.settings.language)}</option>
              <option value="NAGAD">{localizePaymentMethod('NAGAD', '', state.settings.language)}</option>
              <option value="ROCKET">{localizePaymentMethod('ROCKET', '', state.settings.language)}</option>
              <option value="BANK">{localizePaymentMethod('BANK', '', state.settings.language)}</option>
            </select>
          </div>
        </div>

        <div>
          <label className="mb-1 block font-semibold text-gray-700">{t.notes}</label>
          <input
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
        </div>

        <button
          type="submit"
          className="w-full rounded-xl bg-[#E02424] py-2.5 font-bold text-white hover:bg-red-700"
        >
          {t.save}
        </button>
        </form>
      )}

      <div
        className={`rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-2.5 ${
          canManageExpenses ? 'lg:col-span-8' : 'lg:col-span-12'
        }`}
      >
        <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.navExpenses}</h2>
        {visibleExpenses.map((exp) => (
          <div
            key={exp.uuid}
            className="flex items-center justify-between rounded-xl border border-gray-100 bg-gray-50/70 px-4 py-3 text-xs"
          >
            <div>
              <p className="font-bold text-gray-900">{exp.title}</p>
              <p className="text-[11px] text-gray-500">
                {exp.category} • {localizePaymentMethod(exp.paymentMethod, '', state.settings.language)} •{' '}
                {formatDateTime(exp.expenseDate, state.settings.language)}
              </p>
            </div>
            <div className="flex items-center gap-3">
              <span className="font-mono-num font-extrabold text-[#E02424]">
                -{formatBdt(exp.amount)}
              </span>
              {canManageExpenses && (
                <button
                  onClick={() => onDeleteExpense(exp.uuid)}
                  className="rounded-lg p-1.5 text-red-500 hover:bg-red-50"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              )}
            </div>
          </div>
        ))}
        {state.expenses.length > visibleExpenses.length && (
          <button
            type="button"
            onClick={() => setVisibleLimit((v) => v + 60)}
            className="w-full rounded-xl border border-gray-200 bg-white py-2 text-xs font-bold text-[#1565C0] hover:bg-gray-50"
          >
            +{Math.min(60, state.expenses.length - visibleExpenses.length)} ({state.expenses.length - visibleExpenses.length} more)
          </button>
        )}
        {state.expenses.length === 0 && (
          <p className="py-8 text-center text-xs text-gray-500">No expenses recorded yet.</p>
        )}
      </div>
    </div>
  );
}
