// Search and sort for a list (DESIGN.md 5.3): a round search button that opens
// into a field in place, and a sort button with the current key and its arrow.
// The page filters and sorts; this only asks. One per list:
//
//   const tools = createListTools(byId('queue-tools'), { placeholder, sorts, getSort, onSort, onSearch });
//   tools.setCount('12 of 320 songs'); tools.refresh(); tools.clear();
import { escapeHtml, t } from './ui.ts';
import { closeContextMenu, isContextMenuOpen, openContextMenu } from './context-menu.ts';
import { chooseSort } from './song-sort.ts';
import type { Sort, SortKey } from './song-sort.ts';

export interface SortChoice {
  key: SortKey;
  label: () => string;
  /** One direction only (the server sorts): choosing it again changes nothing. */
  fixed?: boolean;
}

export interface ListToolsOptions {
  /** "Search in playlist": names the list; also the button's and the field's label. */
  placeholder: () => string;
  onSearch: (query: string) => void;
  sorts?: SortChoice[];
  getSort?: () => Sort;
  onSort?: (sort: Sort) => void;
  /** ↓ from the field: the first row. */
  toList?: () => void;
  inputId?: string;
}

export interface ListTools {
  readonly query: string;
  readonly input: HTMLInputElement;
  /** What is shown beside the field while there is text ("12 of 320 songs"), '' for nothing. */
  setCount(text: string): void;
  /** Empty the field and close it, without calling onSearch. */
  clear(): void;
  /** The sort, the language or the list changed. */
  refresh(): void;
  /** Put text in the field (the URL has it) without calling onSearch. */
  setQuery(text: string): void;
  disable(on: boolean): void;
}

const SEARCH = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg>';
const CLEAR = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg>';
const SORT = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z"/></svg>';

export const arrow = (sort: Sort): string => (sort.key === 'custom' ? '' : sort.dir === 'asc' ? ' ↑' : ' ↓');

export function createListTools(root: HTMLElement, opts: ListToolsOptions): ListTools {
  const sorts = opts.sorts || [];
  root.classList.add('list-tools');
  root.innerHTML = `<span class="list-tools-count" role="status"></span>
    <div class="list-tools-search" role="search">
      <button type="button" class="btn-text theme-secondary btn-icon list-tools-open" aria-expanded="false">${SEARCH}</button>
      <input type="search" class="form-control list-tools-input" autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="search"${opts.inputId ? ` id="${opts.inputId}"` : ''} hidden>
      <button type="button" class="btn-text theme-secondary btn-icon btn-sm list-tools-clear" hidden>${CLEAR}</button>
    </div>${sorts.length ? `<button type="button" class="btn-text theme-secondary list-tools-sort" aria-haspopup="menu" aria-expanded="false"><span class="text-truncate"></span>${SORT}</button>` : ''}`;
  const $ = <T extends HTMLElement>(sel: string): T => root.querySelector(sel) as T;
  const open = $<HTMLButtonElement>('.list-tools-open');
  const input = $<HTMLInputElement>('.list-tools-input');
  const clear = $<HTMLButtonElement>('.list-tools-clear');
  const count = $('.list-tools-count');
  const sortBtn = root.querySelector<HTMLButtonElement>('.list-tools-sort');
  let query = '';

  const isOpen = (): boolean => root.classList.contains('is-searching');
  function setOpen(on: boolean): void {
    root.classList.toggle('is-searching', on);
    input.hidden = !on;
    clear.hidden = !on;
    open.setAttribute('aria-expanded', String(on));
  }
  function search(text: string): void {
    if (text === query) return;
    query = text;
    opts.onSearch(text);
  }
  function close(): void {
    input.value = '';
    setOpen(false);
    search('');
  }
  open.addEventListener('click', () => {
    if (!isOpen()) setOpen(true);
    input.focus();
  });
  clear.addEventListener('click', () => {
    if (input.value) { input.value = ''; search(''); input.focus(); } else { close(); open.focus(); }
  });
  input.addEventListener('input', () => search(input.value));
  input.addEventListener('keydown', (e) => {
    if (e.isComposing) return;
    if (e.key === 'Escape') {
      e.preventDefault();
      e.stopPropagation();
      if (input.value) { input.value = ''; search(''); } else { close(); open.focus(); }
    } else if (e.key === 'ArrowDown' && opts.toList) { e.preventDefault(); opts.toList(); }
  });
  // Left empty: it folds back into its button.
  input.addEventListener('blur', () => setTimeout(() => {
    if (isOpen() && !input.value && !root.contains(document.activeElement)) close();
  }, 150));

  function refresh(): void {
    const name = opts.placeholder();
    input.placeholder = name;
    input.setAttribute('aria-label', name);
    open.setAttribute('aria-label', name);
    open.title = name;
    const label = t('sidebar.clearSearch', 'Clear search');
    clear.setAttribute('aria-label', label);
    clear.title = label;
    if (!sortBtn || !opts.getSort) return;
    const sort = opts.getSort();
    const choice = sorts.find((s) => s.key === sort.key) || sorts[0];
    const text = `${choice.label()}${choice.fixed ? '' : arrow(sort)}`;
    (sortBtn.firstElementChild as HTMLElement).textContent = text;
    const said = `${t('sidebar.sortBy', 'Sort by')}: ${text}`;
    sortBtn.setAttribute('aria-label', said);
    sortBtn.title = said;
  }

  sortBtn?.addEventListener('click', (e) => {
    if (isContextMenuOpen() && sortBtn.getAttribute('aria-expanded') === 'true') { closeContextMenu(); return; }
    const sort = (opts.getSort as () => Sort)();
    openContextMenu({ anchor: sortBtn }, [
      { header: t('sidebar.sortBy', 'Sort by') },
      ...sorts.map((s) => ({
        label: `${s.label()}${s.key === sort.key && !s.fixed ? arrow(sort) : ''}`,
        checked: s.key === sort.key,
        onSelect: () => {
          if (s.fixed && s.key === sort.key) return;
          opts.onSort?.(s.fixed ? { key: s.key, dir: 'asc' } : chooseSort(sort, s.key));
          refresh();
        },
      })),
    ], { label: t('sidebar.sortBy', 'Sort by'), trigger: sortBtn, focusFirst: e.detail === 0, sheet: true, className: 'list-tools-menu' });
  });
  window.addEventListener('languageChanged', refresh);
  refresh();

  return {
    get query() { return query; },
    input,
    setCount(text) { if (count.textContent !== text) count.textContent = text; },
    clear() { query = ''; input.value = ''; setOpen(false); this.setCount(''); },
    refresh,
    setQuery(text) { query = text; input.value = text; if (text || isOpen()) setOpen(!!text); },
    disable(on) { open.disabled = on; if (sortBtn) sortBtn.disabled = on; },
  };
}

/** "No songs match “…”" and its button; the caller's click handler looks for .list-clear. */
export function noMatchHtml(text: string): string {
  return `<li class="app-empty queue-empty"><p class="mb-0 text-break">${escapeHtml(text)}</p><div class="mt-4"><button type="button" class="btn btn-sm list-clear">${escapeHtml(t('sidebar.clearSearch', 'Clear search'))}</button></div></li>`;
}
