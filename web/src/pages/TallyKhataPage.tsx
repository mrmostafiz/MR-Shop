import { useDeferredValue, useMemo, useRef, useState } from 'react';
import {
  ArrowDownLeft,
  ArrowUpRight,
  BookText,
  Calendar,
  Camera,
  Clock,
  MapPin,
  Pencil,
  Phone,
  Plus,
  Search,
  Trash2,
  UserPlus,
  X,
} from 'lucide-react';
import { formatBdt, formatDate, formatTime, type WebStrings } from '../i18n/strings';
import type { ShopState, TallyEntry, TallyPerson } from '../types';
import { computeTallyEntriesWithBalance } from '../utils/businessAnalytics';

interface Props {
  state: ShopState;
  t: WebStrings;
  onUpsertPerson: (input: {
    uuid?: string;
    name: string;
    phone: string;
    address?: string;
    photoData?: string;
    notes: string;
  }) => TallyPerson | null;
  onDeletePerson: (personUuid: string) => void;
  onAddEntry: (input: {
    personUuid: string;
    entryType: 'GIVEN' | 'RECEIVED';
    amount: number;
    purpose: string;
    notes: string;
    entryDate?: number;
  }) => TallyEntry | null;
  onDeleteEntry: (entryUuid: string) => void;
}

const AVATAR_MAX_CHARS = 14_000;

async function compressImageFileToAvatarDataUrl(file: File): Promise<string> {
  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error('Failed to load image'));
      el.src = objectUrl;
    });

    const side = Math.max(1, Math.min(img.naturalWidth || img.width, img.naturalHeight || img.height));
    const sx = Math.max(0, Math.floor(((img.naturalWidth || img.width) - side) / 2));
    const sy = Math.max(0, Math.floor(((img.naturalHeight || img.height) - side) / 2));

    const attempts: Array<{ dim: number; qualities: number[] }> = [
      { dim: 192, qualities: [0.76, 0.6, 0.44, 0.32] },
      { dim: 144, qualities: [0.55, 0.4, 0.28] },
    ];

    let lastUrl = '';
    for (const { dim, qualities } of attempts) {
      const canvas = document.createElement('canvas');
      canvas.width = dim;
      canvas.height = dim;
      const ctx = canvas.getContext('2d');
      if (!ctx) break;
      ctx.drawImage(img, sx, sy, side, side, 0, 0, dim, dim);
      for (const q of qualities) {
        lastUrl = canvas.toDataURL('image/jpeg', q);
        if (lastUrl.length <= AVATAR_MAX_CHARS) {
          return lastUrl;
        }
      }
    }
    return lastUrl;
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

function TallyAvatar({
  name,
  photoData,
  sizeClass = 'h-11 w-11 text-sm',
}: {
  name: string;
  photoData?: string;
  sizeClass?: string;
}) {
  if (photoData && photoData.startsWith('data:image/')) {
    return (
      <img
        src={photoData}
        alt={name}
        className={`${sizeClass} shrink-0 rounded-full object-cover border border-[#1565C0]/25 bg-blue-50`}
      />
    );
  }
  const initial = (name.trim()[0] ?? '?').toUpperCase();
  return (
    <div
      className={`${sizeClass} shrink-0 rounded-full bg-blue-50 text-[#1565C0] border border-[#1565C0]/20 flex items-center justify-center font-extrabold`}
    >
      {initial}
    </div>
  );
}

export function TallyKhataPage({
  state,
  t,
  onUpsertPerson,
  onDeletePerson,
  onAddEntry,
  onDeleteEntry,
}: Props) {
  const lang = state.settings.language;
  const [searchQuery, setSearchQuery] = useState('');
  const deferredSearch = useDeferredValue(searchQuery);
  const [visibleLimit, setVisibleLimit] = useState(60);
  const [selectedPersonUuid, setSelectedPersonUuid] = useState<string>(
    () => state.tallyPersons[0]?.uuid ?? ''
  );

  const [personModalOpen, setPersonModalOpen] = useState(false);
  const [editingPerson, setEditingPerson] = useState<TallyPerson | null>(null);
  const [personName, setPersonName] = useState('');
  const [personPhone, setPersonPhone] = useState('');
  const [personAddress, setPersonAddress] = useState('');
  const [personPhotoData, setPersonPhotoData] = useState('');
  const [personNotes, setPersonNotes] = useState('');
  const [photoBusy, setPhotoBusy] = useState(false);
  const photoInputRef = useRef<HTMLInputElement | null>(null);

  const [entryModalType, setEntryModalType] = useState<'GIVEN' | 'RECEIVED' | null>(null);
  const [entryAmount, setEntryAmount] = useState('');
  const [entryPurpose, setEntryPurpose] = useState('');
  const [entryNotes, setEntryNotes] = useState('');
  const [entryTimestamp, setEntryTimestamp] = useState<number>(Date.now());
  const [entryError, setEntryError] = useState('');

  const { totalReceivable, totalAdvance } = useMemo(() => {
    let rec = 0;
    let adv = 0;
    for (const p of state.tallyPersons) {
      if (p.netBalance > 0) rec += p.netBalance;
      else if (p.netBalance < 0) adv += -p.netBalance;
    }
    return { totalReceivable: rec, totalAdvance: adv };
  }, [state.tallyPersons]);

  const filteredPersons = useMemo(() => {
    const q = deferredSearch.trim().toLowerCase();
    const list = state.tallyPersons
      .slice()
      .sort((a, b) => b.lastEntryAt - a.lastEntryAt || b.updatedAt - a.updatedAt);
    if (!q) return list;
    return list.filter(
      (p) =>
        p.name.toLowerCase().includes(q) ||
        p.phone.toLowerCase().includes(q) ||
        (p.address ?? '').toLowerCase().includes(q)
    );
  }, [state.tallyPersons, deferredSearch]);

  const visiblePersons = useMemo(
    () => filteredPersons.slice(0, visibleLimit),
    [filteredPersons, visibleLimit]
  );

  const selectedPerson = useMemo(
    () =>
      state.tallyPersons.find((p) => p.uuid === selectedPersonUuid) ??
      filteredPersons[0] ??
      null,
    [state.tallyPersons, selectedPersonUuid, filteredPersons]
  );

  const selectedRows = useMemo(() => {
    if (!selectedPerson) return [];
    return computeTallyEntriesWithBalance(state.tallyEntries, selectedPerson.uuid);
  }, [state.tallyEntries, selectedPerson]);

  function openNewPersonModal() {
    setEditingPerson(null);
    setPersonName('');
    setPersonPhone('');
    setPersonAddress('');
    setPersonPhotoData('');
    setPersonNotes('');
    setPhotoBusy(false);
    setPersonModalOpen(true);
  }

  function openEditPersonModal(person: TallyPerson) {
    setEditingPerson(person);
    setPersonName(person.name);
    setPersonPhone(person.phone);
    setPersonAddress(person.address ?? '');
    setPersonPhotoData(person.photoData ?? '');
    setPersonNotes(person.notes);
    setPhotoBusy(false);
    setPersonModalOpen(true);
  }

  async function handlePhotoSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setPhotoBusy(true);
    try {
      const encoded = await compressImageFileToAvatarDataUrl(file);
      if (encoded) setPersonPhotoData(encoded);
    } finally {
      setPhotoBusy(false);
    }
  }

  function openAddEntryModal(type: 'GIVEN' | 'RECEIVED') {
    setEntryModalType(type);
    setEntryAmount('');
    setEntryPurpose('');
    setEntryNotes('');
    setEntryTimestamp(Date.now());
    setEntryError('');
  }

  const quickPurposes =
    lang === 'bn'
      ? ['বাকি মাল', 'নগদ ধার', 'আংশিক পরিশোধ', 'মেরামত খরচ', 'হিসাব সমন্বয়']
      : ['Goods credit', 'Cash loan', 'Partial payment', 'Repair charge', 'Settlement'];

  return (
    <div className="space-y-4">
      {/* Header + Summary Tiles */}
      <div className="flex flex-col gap-3 rounded-2xl border border-gray-200 bg-white p-4 shadow-sm sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 className="flex items-center gap-2 text-base font-extrabold text-[#0D2B5C]">
            <BookText className="h-5 w-5 text-[#1565C0]" />
            {t.tallyKhataTitle}
          </h2>
          <p className="text-xs text-gray-500">{t.tallyKhataSubtitle}</p>
        </div>
        <button
          onClick={openNewPersonModal}
          className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-[#1565C0] px-4 py-2.5 text-xs font-bold text-white shadow-sm hover:bg-[#0D2B5C]"
        >
          <UserPlus className="h-4 w-4" />
          {t.addTallyPerson}
        </button>
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <div className="rounded-2xl border border-red-200 bg-red-50/70 p-4">
          <p className="text-xs font-bold text-[#B91C1C]">{t.totalReceivableLabel}</p>
          <p className="mt-1 font-mono-num text-xl font-extrabold text-[#DC2626]">
            {formatBdt(totalReceivable)}
          </p>
        </div>
        <div className="rounded-2xl border border-emerald-200 bg-emerald-50/70 p-4">
          <p className="text-xs font-bold text-[#047857]">{t.totalPayableAdvanceLabel}</p>
          <p className="mt-1 font-mono-num text-xl font-extrabold text-[#059669]">
            {formatBdt(totalAdvance)}
          </p>
        </div>
      </div>

      {/* Master-Detail View */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Left: Person List */}
        <div className="space-y-3 lg:col-span-5">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-gray-400" />
            <input
              value={searchQuery}
              onChange={(e) => {
                setSearchQuery(e.target.value);
                setVisibleLimit(60);
              }}
              placeholder={t.tallySearchHint}
              className="w-full rounded-xl border border-gray-200 bg-white py-2 pl-9 pr-3 text-xs shadow-sm focus:border-[#1565C0] focus:outline-none"
            />
          </div>

          <div className="space-y-2 max-h-[600px] overflow-y-auto pr-0.5">
            {filteredPersons.length === 0 ? (
              <div className="rounded-2xl border border-dashed border-gray-300 bg-white p-8 text-center text-xs text-gray-500">
                {t.tallyNoPersonsMsg}
              </div>
            ) : (
              visiblePersons.map((p) => {
                const isSelected = selectedPerson?.uuid === p.uuid;
                const isRec = p.netBalance > 0;
                const isAdv = p.netBalance < 0;
                return (
                  <button
                    key={p.uuid}
                    onClick={() => setSelectedPersonUuid(p.uuid)}
                    className={`flex w-full items-center justify-between gap-3 rounded-2xl border p-3.5 text-left transition ${
                      isSelected
                        ? 'border-[#1565C0] bg-blue-50/60 shadow-sm'
                        : 'border-gray-200 bg-white hover:border-gray-300'
                    }`}
                  >
                    <div className="flex min-w-0 flex-1 items-center gap-3">
                      <TallyAvatar name={p.name} photoData={p.photoData} sizeClass="h-11 w-11 text-sm" />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-extrabold text-[#0D2B5C]">{p.name}</p>
                        {p.phone && (
                          <p className="mt-0.5 flex items-center gap-1 truncate text-[11px] text-gray-500">
                            <Phone className="h-3 w-3 shrink-0" />
                            <span className="truncate">{p.phone}</span>
                          </p>
                        )}
                        {p.address && (
                          <p className="mt-0.5 flex items-center gap-1 truncate text-[11px] text-gray-500">
                            <MapPin className="h-3 w-3 shrink-0 text-[#1565C0]" />
                            <span className="truncate">{p.address}</span>
                          </p>
                        )}
                        <p className="mt-1 text-[10px] text-gray-400">
                          {formatDate(p.lastEntryAt, lang)} • {formatTime(p.lastEntryAt, lang)}
                        </p>
                      </div>
                    </div>
                    <div className="shrink-0 text-right">
                      <p
                        className={`font-mono-num text-sm font-extrabold ${
                          isRec
                            ? 'text-[#DC2626]'
                            : isAdv
                              ? 'text-[#059669]'
                              : 'text-[#1565C0]'
                        }`}
                      >
                        {formatBdt(Math.abs(p.netBalance))}
                      </p>
                      <span
                        className={`mt-1 inline-block rounded-full px-2 py-0.5 text-[10px] font-bold ${
                          isRec
                            ? 'bg-red-100 text-[#B91C1C]'
                            : isAdv
                              ? 'bg-emerald-100 text-[#047857]'
                              : 'bg-blue-100 text-[#1565C0]'
                        }`}
                      >
                        {isRec ? t.receivableBadge : isAdv ? t.advanceBadge : t.settledBadge}
                      </span>
                    </div>
                  </button>
                );
              })
            )}
            {filteredPersons.length > visibleLimit && (
              <button
                type="button"
                onClick={() => setVisibleLimit((n) => n + 60)}
                className="w-full rounded-xl border border-gray-200 bg-white py-2 text-xs font-bold text-[#1565C0] hover:bg-blue-50"
              >
                {lang === 'bn'
                  ? `আরো দেখুন (${filteredPersons.length - visibleLimit} বাকি)`
                  : `Show more (${filteredPersons.length - visibleLimit} remaining)`}
              </button>
            )}
          </div>
        </div>

        {/* Right: Person Detail Ledger */}
        <div className="lg:col-span-7">
          {!selectedPerson ? (
            <div className="rounded-2xl border border-dashed border-gray-300 bg-white p-10 text-center text-xs text-gray-500">
              {t.tallySelectPersonHint}
            </div>
          ) : (
            <div className="space-y-4">
              {/* Person Header Card */}
              <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex min-w-0 items-start gap-3">
                    <TallyAvatar
                      name={selectedPerson.name}
                      photoData={selectedPerson.photoData}
                      sizeClass="h-14 w-14 text-lg"
                    />
                    <div className="min-w-0">
                      <h3 className="text-base font-extrabold text-[#0D2B5C]">
                        {selectedPerson.name}
                      </h3>
                      {selectedPerson.phone && (
                        <p className="mt-0.5 flex items-center gap-1 text-xs text-gray-600">
                          <Phone className="h-3.5 w-3.5 text-[#1565C0]" />
                          {selectedPerson.phone}
                        </p>
                      )}
                      {selectedPerson.address && (
                        <p className="mt-0.5 flex items-center gap-1 text-xs text-gray-600">
                          <MapPin className="h-3.5 w-3.5 shrink-0 text-[#1565C0]" />
                          <span>{selectedPerson.address}</span>
                        </p>
                      )}
                      {selectedPerson.notes && (
                        <p className="mt-0.5 text-xs text-gray-500">{selectedPerson.notes}</p>
                      )}
                    </div>
                  </div>
                  <div className="flex shrink-0 items-center gap-1">
                    <button
                      onClick={() => openEditPersonModal(selectedPerson)}
                      className="rounded-lg p-2 text-gray-500 hover:bg-gray-100 hover:text-[#1565C0]"
                      title={t.edit}
                    >
                      <Pencil className="h-4 w-4" />
                    </button>
                    <button
                      onClick={() => {
                        if (window.confirm(t.deletePersonConfirmMsg)) {
                          onDeletePerson(selectedPerson.uuid);
                          setSelectedPersonUuid('');
                        }
                      }}
                      className="rounded-lg p-2 text-gray-500 hover:bg-red-50 hover:text-[#DC2626]"
                      title={t.delete}
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                <div className="mt-4 grid grid-cols-3 gap-2 rounded-xl bg-gray-50 p-3 text-xs">
                  <div>
                    <p className="text-[11px] text-gray-500">{t.totalGivenLabel}</p>
                    <p className="font-mono-num font-extrabold text-[#DC2626]">
                      {formatBdt(selectedPerson.totalGiven)}
                    </p>
                  </div>
                  <div>
                    <p className="text-[11px] text-gray-500">{t.totalReceivedLabel}</p>
                    <p className="font-mono-num font-extrabold text-[#059669]">
                      {formatBdt(selectedPerson.totalReceived)}
                    </p>
                  </div>
                  <div className="text-right">
                    <p className="text-[11px] text-gray-500">{t.netBalanceLabel}</p>
                    <p
                      className={`font-mono-num text-sm font-extrabold ${
                        selectedPerson.netBalance > 0
                          ? 'text-[#DC2626]'
                          : selectedPerson.netBalance < 0
                            ? 'text-[#059669]'
                            : 'text-[#1565C0]'
                      }`}
                    >
                      {formatBdt(Math.abs(selectedPerson.netBalance))}{' '}
                      <span className="text-[10px]">
                        (
                        {selectedPerson.netBalance > 0
                          ? t.receivableBadge
                          : selectedPerson.netBalance < 0
                            ? t.advanceBadge
                            : t.settledBadge}
                        )
                      </span>
                    </p>
                  </div>
                </div>

                <div className="mt-3 grid grid-cols-2 gap-2.5">
                  <button
                    onClick={() => openAddEntryModal('GIVEN')}
                    className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-[#DC2626] px-3 py-2.5 text-xs font-bold text-white shadow-sm hover:bg-[#B91C1C]"
                  >
                    <ArrowUpRight className="h-4 w-4" />
                    {t.giveCreditLabel}
                  </button>
                  <button
                    onClick={() => openAddEntryModal('RECEIVED')}
                    className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-[#059669] px-3 py-2.5 text-xs font-bold text-white shadow-sm hover:bg-[#047857]"
                  >
                    <ArrowDownLeft className="h-4 w-4" />
                    {t.receivePaymentLabel}
                  </button>
                </div>
              </div>

              {/* Entry Details List */}
              <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
                <div className="mb-3 flex items-center justify-between">
                  <h4 className="text-xs font-extrabold text-[#0D2B5C]">
                    {t.transactionHistory} ({selectedRows.length})
                  </h4>
                  <button
                    onClick={() => openAddEntryModal('GIVEN')}
                    className="inline-flex items-center gap-1 text-xs font-bold text-[#1565C0] hover:underline"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    {t.addTallyEntry}
                  </button>
                </div>

                {selectedRows.length === 0 ? (
                  <p className="rounded-xl bg-gray-50 p-6 text-center text-xs text-gray-500">
                    {t.tallyNoEntriesMsg}
                  </p>
                ) : (
                  <div className="space-y-2.5">
                    {selectedRows.map(({ entry, runningBalance }) => {
                      const isGiven = entry.entryType === 'GIVEN';
                      return (
                        <div
                          key={entry.uuid}
                          className={`rounded-xl border p-3 ${
                            isGiven
                              ? 'border-red-200/80 bg-red-50/30'
                              : 'border-emerald-200/80 bg-emerald-50/30'
                          }`}
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span
                              className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-bold ${
                                isGiven
                                  ? 'bg-red-100 text-[#B91C1C]'
                                  : 'bg-emerald-100 text-[#047857]'
                              }`}
                            >
                              {isGiven ? t.giveCreditLabel : t.receivePaymentLabel}
                            </span>
                            <div className="flex items-center gap-2">
                              <span
                                className={`font-mono-num text-sm font-extrabold ${
                                  isGiven ? 'text-[#DC2626]' : 'text-[#059669]'
                                }`}
                              >
                                {isGiven ? '+' : '-'}
                                {formatBdt(entry.amount)}
                              </span>
                              <button
                                onClick={() => onDeleteEntry(entry.uuid)}
                                className="rounded-lg p-1 text-gray-400 hover:bg-white hover:text-[#DC2626]"
                                title={t.delete}
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </button>
                            </div>
                          </div>

                          <p className="mt-2 text-xs font-bold text-[#0D2B5C]">
                            <span className="text-gray-500">{t.entryPurposeLabel}: </span>
                            {entry.purpose || '-'}
                          </p>
                          {entry.notes && (
                            <p className="mt-0.5 text-[11px] text-gray-600">
                              {t.notes}: {entry.notes}
                            </p>
                          )}

                          <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 border-t border-gray-200/70 pt-2 text-[11px] text-gray-600">
                            <div className="flex flex-wrap items-center gap-3">
                              <span className="inline-flex items-center gap-1 font-medium">
                                <Calendar className="h-3.5 w-3.5 text-[#1565C0]" />
                                {t.entryDateLabel}: {formatDate(entry.entryDate, lang)}
                              </span>
                              <span className="inline-flex items-center gap-1 font-medium">
                                <Clock className="h-3.5 w-3.5 text-[#1565C0]" />
                                {t.entryTimeLabel}: {formatTime(entry.entryDate, lang)}
                              </span>
                            </div>
                            <span className="font-mono-num font-bold text-[#0D2B5C]">
                              {t.netBalanceLabel}: {formatBdt(Math.abs(runningBalance))}
                            </span>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Add / Edit Person Modal */}
      {personModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!personName.trim() || photoBusy) return;
              const saved = onUpsertPerson({
                uuid: editingPerson?.uuid,
                name: personName,
                phone: personPhone,
                address: personAddress,
                photoData: personPhotoData,
                notes: personNotes,
              });
              if (saved) setSelectedPersonUuid(saved.uuid);
              setPersonModalOpen(false);
            }}
            className="max-h-[90vh] w-full max-w-md overflow-y-auto rounded-2xl bg-white p-5 shadow-2xl space-y-3 text-xs"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-extrabold text-[#0D2B5C]">
                {editingPerson ? t.editTallyPerson : t.addTallyPerson}
              </h3>
              <button
                type="button"
                onClick={() => setPersonModalOpen(false)}
                className="rounded-full p-1 text-gray-400 hover:bg-gray-100"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {/* Customer Photo Picker */}
            <div className="flex items-center gap-3 rounded-xl border border-gray-200 bg-gray-50/70 p-3">
              <TallyAvatar
                name={personName || '?'}
                photoData={personPhotoData}
                sizeClass="h-14 w-14 text-lg"
              />
              <div className="flex-1 space-y-1.5">
                <p className="font-bold text-[#0D2B5C]">{t.tallyPhotoLabel}</p>
                <div className="flex flex-wrap items-center gap-2">
                  <input
                    ref={photoInputRef}
                    type="file"
                    accept="image/*"
                    className="hidden"
                    onChange={(e) => void handlePhotoSelected(e)}
                  />
                  <button
                    type="button"
                    disabled={photoBusy}
                    onClick={() => photoInputRef.current?.click()}
                    className="inline-flex items-center gap-1 rounded-lg border border-[#1565C0]/30 bg-white px-2.5 py-1.5 font-bold text-[#1565C0] hover:bg-blue-50 disabled:opacity-50"
                  >
                    <Camera className="h-3.5 w-3.5" />
                    {photoBusy ? '...' : t.tallyChoosePhoto}
                  </button>
                  {personPhotoData && (
                    <button
                      type="button"
                      onClick={() => setPersonPhotoData('')}
                      className="rounded-lg border border-red-200 bg-white px-2.5 py-1.5 font-bold text-[#DC2626] hover:bg-red-50"
                    >
                      {t.tallyRemovePhoto}
                    </button>
                  )}
                </div>
              </div>
            </div>

            <input
              required
              autoFocus
              value={personName}
              onChange={(e) => setPersonName(e.target.value)}
              placeholder={t.tallyPersonNameHint}
              className="w-full rounded-xl border border-gray-300 px-3 py-2.5"
            />
            <input
              value={personPhone}
              onChange={(e) => setPersonPhone(e.target.value)}
              placeholder={t.shopPhone}
              className="w-full rounded-xl border border-gray-300 px-3 py-2.5"
            />
            <input
              value={personAddress}
              onChange={(e) => setPersonAddress(e.target.value)}
              placeholder={t.tallyAddressLabel}
              className="w-full rounded-xl border border-gray-300 px-3 py-2.5"
            />
            <input
              value={personNotes}
              onChange={(e) => setPersonNotes(e.target.value)}
              placeholder={t.notes}
              className="w-full rounded-xl border border-gray-300 px-3 py-2.5"
            />

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setPersonModalOpen(false)}
                className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-600"
              >
                {t.cancel}
              </button>
              <button
                type="submit"
                disabled={photoBusy}
                className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white disabled:opacity-50"
              >
                {t.save}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Add Tally Entry Modal */}
      {entryModalType && selectedPerson && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const parsedAmount = Number(entryAmount);
              if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
                setEntryError(t.amount);
                return;
              }
              if (!entryPurpose.trim()) {
                setEntryError(t.entryPurposeLabel);
                return;
              }
              onAddEntry({
                personUuid: selectedPerson.uuid,
                entryType: entryModalType,
                amount: parsedAmount,
                purpose: entryPurpose,
                notes: entryNotes,
                entryDate: entryTimestamp,
              });
              setEntryModalType(null);
            }}
            className="w-full max-w-md rounded-2xl bg-white p-5 shadow-2xl space-y-3 text-xs"
          >
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-extrabold text-[#0D2B5C]">
                {selectedPerson.name} — {t.addTallyEntry}
              </h3>
              <button
                type="button"
                onClick={() => setEntryModalType(null)}
                className="rounded-full p-1 text-gray-400 hover:bg-gray-100"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => setEntryModalType('GIVEN')}
                className={`rounded-xl py-2 font-bold border ${
                  entryModalType === 'GIVEN'
                    ? 'border-[#DC2626] bg-[#DC2626] text-white'
                    : 'border-gray-200 bg-gray-50 text-gray-700'
                }`}
              >
                {t.giveCreditLabel}
              </button>
              <button
                type="button"
                onClick={() => setEntryModalType('RECEIVED')}
                className={`rounded-xl py-2 font-bold border ${
                  entryModalType === 'RECEIVED'
                    ? 'border-[#059669] bg-[#059669] text-white'
                    : 'border-gray-200 bg-gray-50 text-gray-700'
                }`}
              >
                {t.receivePaymentLabel}
              </button>
            </div>

            <input
              required
              autoFocus
              type="number"
              min="1"
              step="any"
              value={entryAmount}
              onChange={(e) => {
                setEntryAmount(e.target.value);
                setEntryError('');
              }}
              placeholder={t.amount}
              className="w-full rounded-xl border border-gray-300 px-3 py-2.5 font-mono-num"
            />

            <div>
              <input
                required
                value={entryPurpose}
                onChange={(e) => {
                  setEntryPurpose(e.target.value);
                  setEntryError('');
                }}
                placeholder={`${t.entryPurposeLabel} * (${t.entryPurposeHint})`}
                className="w-full rounded-xl border border-gray-300 px-3 py-2.5"
              />
              <div className="mt-1.5 flex flex-wrap gap-1">
                {quickPurposes.map((preset) => (
                  <button
                    key={preset}
                    type="button"
                    onClick={() => {
                      setEntryPurpose(preset);
                      setEntryError('');
                    }}
                    className="rounded-lg bg-blue-50 px-2 py-1 text-[10px] font-semibold text-[#1565C0] hover:bg-blue-100"
                  >
                    {preset}
                  </button>
                ))}
              </div>
            </div>

            <input
              value={entryNotes}
              onChange={(e) => setEntryNotes(e.target.value)}
              placeholder={t.notes}
              className="w-full rounded-xl border border-gray-300 px-3 py-2.5"
            />

            <div className="flex items-center justify-between rounded-xl bg-gray-50 px-3 py-2 text-[11px] text-gray-600">
              <span className="inline-flex items-center gap-1 font-medium">
                <Calendar className="h-3.5 w-3.5 text-[#1565C0]" />
                {formatDate(entryTimestamp, lang)}
              </span>
              <span className="inline-flex items-center gap-1 font-medium">
                <Clock className="h-3.5 w-3.5 text-[#1565C0]" />
                {formatTime(entryTimestamp, lang)}
              </span>
            </div>

            {entryError && <p className="font-bold text-[#DC2626]">{entryError}</p>}

            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setEntryModalType(null)}
                className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-600"
              >
                {t.cancel}
              </button>
              <button
                type="submit"
                className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
              >
                {t.save}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
