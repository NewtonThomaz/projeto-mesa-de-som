(() => {
  'use strict';

  function normalizeText(value) {
    if (!value) return '';
    return String(value)
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
      .trim();
  }

  function formatDuration(ms) {
    const safeMs = Math.max(0, Number(ms) || 0);
    const totalSeconds = Math.floor(safeMs / 1000);
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;
    const pad = (n) => String(n).padStart(2, '0');
    if (hours > 0) {
      return `${pad(hours)}:${pad(minutes)}:${pad(seconds)}`;
    }
    return `${pad(minutes)}:${pad(seconds)}`;
  }

  // Alternador entre prévia da Mesa de Som e do Editor Visual de Ondas
  const modeButtons = document.querySelectorAll('.mode-btn');
  const screenBoard = document.getElementById('screenBoard');
  const screenTrim = document.getElementById('screenTrim');

  modeButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      const target = btn.dataset.view;
      modeButtons.forEach((b) => b.classList.toggle('is-active', b === btn));
      if (target === 'trim') {
        screenBoard.hidden = true;
        screenTrim.hidden = false;
      } else {
        screenBoard.hidden = false;
        screenTrim.hidden = true;
      }
    });
  });

  // Simulador interativo fiel às regras do app (corta o anterior / pausa o mesmo)
  const demoPads = document.querySelectorAll('.demo-pad');
  const deckTitle = document.getElementById('demoDeckTitle');
  const deckState = document.getElementById('demoDeckState');
  const deckBar = document.getElementById('demoDeckBar');
  const deckTime = document.getElementById('demoDeckTime');

  let activePadBtn = null;
  let activeStatus = 'IDLE'; // IDLE | PLAYING | PAUSED
  let elapsedSec = 0;
  let durationSec = 0;
  let ticker = null;

  function clearTicker() {
    if (ticker !== null) {
      window.clearInterval(ticker);
      ticker = null;
    }
  }

  function renderDemoPads() {
    demoPads.forEach((btn) => {
      const badge = btn.querySelector('.pad-badge');
      btn.classList.remove('is-playing', 'is-paused');
      if (btn === activePadBtn && activeStatus === 'PLAYING') {
        btn.classList.add('is-playing');
        badge.textContent = 'TOCANDO';
      } else if (btn === activePadBtn && activeStatus === 'PAUSED') {
        btn.classList.add('is-paused');
        badge.textContent = 'PAUSADO';
      } else {
        badge.textContent = 'PRONTO';
      }
    });

    if (!activePadBtn || activeStatus === 'IDLE') {
      deckTitle.textContent = 'Toque em um botão acima';
      deckState.textContent = 'AGUARDANDO';
      deckBar.value = 0;
      deckTime.textContent = '00:00 / 00:00';
      return;
    }

    deckTitle.textContent = activePadBtn.dataset.title || 'Som';
    deckState.textContent = activeStatus === 'PLAYING' ? 'TOCANDO' : 'PAUSADO';
    deckBar.value = durationSec > 0 ? Math.min(100, Math.round((elapsedSec / durationSec) * 100)) : 0;
    deckTime.textContent = `${formatDuration(elapsedSec * 1000)} / ${formatDuration(durationSec * 1000)}`;
  }

  function startTicker() {
    clearTicker();
    ticker = window.setInterval(() => {
      if (activeStatus !== 'PLAYING') return;
      elapsedSec += 1;
      if (elapsedSec >= durationSec) {
        activeStatus = 'IDLE';
        activePadBtn = null;
        elapsedSec = 0;
        clearTicker();
      }
      renderDemoPads();
    }, 1000);
  }

  demoPads.forEach((btn) => {
    btn.addEventListener('click', () => {
      if (btn === activePadBtn && activeStatus === 'PLAYING') {
        activeStatus = 'PAUSED';
        clearTicker();
      } else if (btn === activePadBtn && activeStatus === 'PAUSED') {
        activeStatus = 'PLAYING';
        startTicker();
      } else {
        activePadBtn = btn;
        activeStatus = 'PLAYING';
        elapsedSec = 0;
        durationSec = Number(btn.dataset.durationSec) || 60;
        startTicker();
      }
      renderDemoPads();
    });
  });

  renderDemoPads();

  // Explorador pesquisável do acervo real (59 sons)
  const catalogData = Array.isArray(window.MESA_CATALOG) ? window.MESA_CATALOG : [];
  const catalogList = document.getElementById('catalogList');
  const catalogEmpty = document.getElementById('catalogEmpty');
  const catalogSearchInput = document.getElementById('catalogSearchInput');
  const filterChips = document.querySelectorAll('.filter-chip');

  let selectedCategory = 'ALL';
  let searchQuery = '';

  function updateChipCounts() {
    const cornetaCount = catalogData.filter((i) => i.category === 'Toques de Corneta').length;
    const cancoesCount = catalogData.filter((i) => i.category === 'Canções').length;
    filterChips.forEach((chip) => {
      const cat = chip.dataset.category;
      if (cat === 'ALL') chip.textContent = `Todos (${catalogData.length})`;
      if (cat === 'Toques de Corneta') chip.textContent = `Toques de Corneta (${cornetaCount})`;
      if (cat === 'Canções') chip.textContent = `Canções (${cancoesCount})`;
    });
  }

  function renderCatalog() {
    const q = normalizeText(searchQuery);
    const filtered = catalogData.filter((item) => {
      const catOk = selectedCategory === 'ALL' || item.category === selectedCategory;
      const textOk =
        !q ||
        normalizeText(item.title).includes(q) ||
        normalizeText(item.category).includes(q);
      return catOk && textOk;
    });

    catalogList.textContent = '';

    if (filtered.length === 0) {
      catalogEmpty.hidden = false;
      return;
    }

    catalogEmpty.hidden = true;
    const fragment = document.createDocumentFragment();

    filtered.forEach((item) => {
      const li = document.createElement('li');
      li.className = item.category === 'Toques de Corneta' ? 'catalog-item is-corneta' : 'catalog-item';

      const info = document.createElement('span');
      info.className = 'catalog-item-text';

      const title = document.createElement('strong');
      title.textContent = item.title;
      title.title = item.title;

      const meta = document.createElement('small');
      meta.textContent = item.category;

      info.appendChild(title);
      info.appendChild(meta);

      const timeEl = document.createElement('time');
      timeEl.textContent = formatDuration(item.durationMs);

      li.appendChild(info);
      li.appendChild(timeEl);
      fragment.appendChild(li);
    });

    catalogList.appendChild(fragment);
  }

  filterChips.forEach((chip) => {
    chip.addEventListener('click', () => {
      selectedCategory = chip.dataset.category || 'ALL';
      filterChips.forEach((c) => c.classList.toggle('is-active', c === chip));
      renderCatalog();
    });
  });

  if (catalogSearchInput) {
    catalogSearchInput.addEventListener('input', (event) => {
      searchQuery = event.target.value || '';
      renderCatalog();
    });
  }

  updateChipCounts();
  renderCatalog();
})();
