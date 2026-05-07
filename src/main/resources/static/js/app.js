const API = window.location.origin + '/api/stock';

let priceChart = null;
let currentCode = 'sh600519';

const QUICK_STOCKS = [
    { code: 'sh600519', name: '贵州茅台' },
    { code: 'sz000858', name: '五粮液' },
    { code: 'sh600036', name: '招商银行' },
    { code: 'sh600276', name: '恒瑞医药' },
    { code: 'sh601318', name: '中国平安' }
];

// ========== Init ==========
function init() {
    renderQuickStocks();
    const input = $('searchInput'), suggestEl = $('suggestions');

    $('searchBtn').addEventListener('click', handleSearch);
    input.addEventListener('keydown', e => {
        if (e.key === 'Enter') {
            if (suggestEl.classList.contains('show') && suggestIndex >= 0) {
                const items = suggestEl.querySelectorAll('.suggestion-item');
                if (items[suggestIndex]) items[suggestIndex].click();
            } else handleSearch();
        } else if (e.key === 'ArrowDown') { e.preventDefault(); navigateSuggest(1); }
        else if (e.key === 'ArrowUp') { e.preventDefault(); navigateSuggest(-1); }
        else if (e.key === 'Escape') hideSuggestions();
    });
    input.addEventListener('input', () => {
        clearTimeout(suggestTimer);
        const v = input.value.trim();
        if (v.length < 1) { hideSuggestions(); return; }
        suggestTimer = setTimeout(() => fetchSuggestions(v), 200);
    });
    document.addEventListener('click', e => {
        if (!e.target.closest('.search-wrapper')) hideSuggestions();
    });

    updateHeaderTime();
    setInterval(updateHeaderTime, 1000);

    // Scroll-to-top
    const sb = $('scrollTopBtn');
    if (sb) {
        window.addEventListener('scroll', () => sb.classList.toggle('show', window.scrollY > 300));
        sb.addEventListener('click', () => window.scrollTo({ top: 0, behavior: 'smooth' }));
    }

    // Rec tabs (今日荐股 / 隔日交易)
    $('refreshPoolBtn').addEventListener('click', loadStockPool);
    $('poolSearch').addEventListener('input', filterStockPool);
    document.querySelectorAll('.rec-tab').forEach(tab => {
        tab.addEventListener('click', function() {
            document.querySelectorAll('.rec-tab').forEach(t => t.classList.remove('active'));
            this.classList.add('active');
            renderRecTabContent();
        });
    });

    // Pool filters
    document.querySelectorAll('.pool-filter').forEach(btn => {
        btn.addEventListener('click', function() {
            document.querySelectorAll('.pool-filter').forEach(b => b.classList.remove('active'));
            this.classList.add('active');
            filterStockPool();
        });
    });

    // Chart day tabs
    document.querySelectorAll('.chart-tab').forEach(tab => {
        tab.addEventListener('click', function() {
            document.querySelectorAll('.chart-tab').forEach(t => t.classList.remove('active'));
            this.classList.add('active');
            loadStock(currentCode);
        });
    });

    // Review log
    $('reviewLogBtn').addEventListener('click', toggleReviewPanel);
    $('reviewLogClose').addEventListener('click', hideReviewPanel);
    $('reviewAddBtn').addEventListener('click', addReviewEntry);

    // Boot
    loadStockPool();
    loadStock(currentCode);
    loadRecTab();
    loadReviewLog();

    // Market overview
    loadMarketOverview();
    $('refreshMarketBtn').addEventListener('click', loadMarketOverview);
    setInterval(loadMarketOverview, 60000);

    // Market sub-tab switching
    document.querySelectorAll('.mstab').forEach(function(tab) {
        tab.addEventListener('click', function() {
            document.querySelectorAll('.mstab').forEach(function(t) { t.classList.remove('active'); });
            this.classList.add('active');
            renderMarketSubTab();
        });
    });
}

// ========== Search ==========
let suggestIndex = -1, suggestTimer;

function navigateSuggest(dir) {
    const el = $('suggestions');
    if (!el.classList.contains('show')) return;
    const items = el.querySelectorAll('.suggestion-item');
    if (!items.length) return;
    items.forEach(i => i.classList.remove('active'));
    suggestIndex = Math.max(0, Math.min(items.length - 1, suggestIndex + dir));
    items[suggestIndex].classList.add('active');
    items[suggestIndex].scrollIntoView({ block: 'nearest' });
}

async function fetchSuggestions(q) {
    try { renderSuggestions(await fetchJSON('/search?q=' + encodeURIComponent(q))); }
    catch(e) {}
}

function renderSuggestions(items) {
    const el = $('suggestions');
    el.innerHTML = '';
    if (!items || !items.length) {
        el.innerHTML = '<div class="no-suggestions">未找到匹配的股票</div>';
        el.classList.add('show'); suggestIndex = -1; return;
    }
    items.slice(0, 10).forEach((s, i) => {
        const d = document.createElement('div');
        d.className = 'suggestion-item';
        d.innerHTML = '<span class="s-name">' + s.name + '</span><span class="s-code">' + s.code + '</span>';
        d.addEventListener('click', () => { $('searchInput').value = s.code; currentCode = s.code; hideSuggestions(); loadStock(s.code); });
        d.addEventListener('mouseenter', () => { el.querySelectorAll('.suggestion-item').forEach(x => x.classList.remove('active')); d.classList.add('active'); suggestIndex = i; });
        el.appendChild(d);
    });
    el.classList.add('show'); suggestIndex = -1;
}

function hideSuggestions() { $('suggestions').classList.remove('show'); $('suggestions').innerHTML = ''; suggestIndex = -1; }

function renderQuickStocks() {
    const c = $('quickCodes'); c.innerHTML = '';
    QUICK_STOCKS.forEach(s => {
        const b = document.createElement('button');
        b.textContent = s.name;
        b.addEventListener('click', () => { currentCode = s.code; $('searchInput').value = s.code; loadStock(s.code); });
        c.appendChild(b);
    });
}

async function handleSearch() {
    const input = $('searchInput').value.trim();
    if (!input) return;
    hideSuggestions();
    let code = input;
    if (/^(sh|sz)\d+/i.test(code)) { currentCode = code.toLowerCase(); loadStock(currentCode); return; }
    if (/^\d+$/.test(code)) { code = (code.startsWith('6') ? 'sh' : 'sz') + code; currentCode = code; loadStock(code); return; }
    try {
        const r = await fetchJSON('/search?q=' + encodeURIComponent(input));
        if (r && r.length) { $('searchInput').value = r[0].code; currentCode = r[0].code; loadStock(r[0].code); }
        else showError('未找到匹配的股票');
    } catch(e) { showError('搜索失败'); }
}

// ========== Data loading ==========
async function loadStock(code) {
    $('loading').classList.remove('hidden');
    hideError();
    $('content').classList.add('hidden');
    try {
        const [quote, analysis, history, decisionBoard] = await Promise.all([
            fetchJSON('/quote?code=' + code),
            fetchJSON('/analysis?code=' + code),
            fetchJSON('/history?code=' + code + '&days=' + getChartDays()),
            fetchJSON('/decision-board?code=' + code)
        ]);
        $('content').classList.remove('hidden');
        renderQuote(quote);
        renderStatsBar(quote);
        renderChart(history, quote, analysis);
        renderInfoPanel(quote, analysis);
        renderAdvicePanel(decisionBoard);
        renderSignalsCompact(analysis);
        highlightPoolStock(code);
        updateWatchlistUI(quote);
    } catch(err) {
        showError(err.message || '获取数据失败');
    } finally { $('loading').classList.add('hidden'); }
}

function getChartDays() {
    const active = document.querySelector('.chart-tab.active');
    return active ? parseInt(active.dataset.days) : 60;
}

async function fetchJSON(path) {
    const r = await fetch(API + path);
    if (!r.ok) throw new Error('请求失败 (' + r.status + ')');
    return r.json();
}

// ========== Sidebar: Stock Pool ==========
let poolData = [];
let recommendedCodes = new Set();

async function loadStockPool() {
    $('poolList').innerHTML = '<div class="pool-loading">加载信号池...</div>';
    try {
        const [trend, buy, daytrade, recommendations] = await Promise.all([
            fetchJSON('/ranking?limit=50'),
            fetchJSON('/ranking/short-term-buy?limit=50'),
            fetchJSON('/ranking/day-trade?limit=50'),
            fetchJSON('/recommendation')
        ]);
        // Track recommended stock codes
        recommendedCodes.clear();
        (recommendations || []).forEach(r => { recommendedCodes.add(r.code); });
        // Merge by code
        const map = new Map();
        (trend || []).forEach(s => {
            map.set(s.code, { ...s, inTrend: true, inBuy: false, inDaytrade: false, isRecommended: recommendedCodes.has(s.code) });
        });
        (buy || []).forEach(s => {
            const existing = map.get(s.code);
            if (existing) {
                existing.inBuy = true;
                existing.isRecommended = existing.isRecommended || recommendedCodes.has(existing.code);
                if (s.score > existing.score) existing.score = s.score;
            } else map.set(s.code, { ...s, inTrend: false, inBuy: true, inDaytrade: false, isRecommended: recommendedCodes.has(s.code) });
        });
        (daytrade || []).forEach(s => {
            const existing = map.get(s.code);
            if (existing) {
                existing.inDaytrade = true;
                existing.isRecommended = existing.isRecommended || recommendedCodes.has(existing.code);
                if (s.score > existing.score) existing.score = s.score;
            } else map.set(s.code, { ...s, inTrend: false, inBuy: false, inDaytrade: true, isRecommended: recommendedCodes.has(s.code) });
        });
        // Add recommended stocks not in any ranking
        (recommendations || []).forEach(r => {
            if (!map.has(r.code)) {
                map.set(r.code, {
                    code: r.code, name: r.name, score: r.total_score || 60,
                    change_percent: r.change_percent, current_price: r.current_price,
                    inTrend: false, inBuy: false, inDaytrade: false, isRecommended: true
                });
            }
        });
        poolData = Array.from(map.values()).sort((a, b) => b.score - a.score);
        renderPool(poolData);
    } catch(e) {
        $('poolList').innerHTML = '<div class="pool-loading">加载失败</div>';
    }
}

function filterStockPool() {
    const q = ($('poolSearch').value || '').toLowerCase();
    const activeFilter = document.querySelector('.pool-filter.active');
    const filter = activeFilter ? activeFilter.dataset.filter : 'all';
    let filtered = poolData;
    if (q) filtered = filtered.filter(s => s.name.includes(q) || s.code.includes(q));
    if (filter === 'strong') filtered = filtered.filter(s => s.score >= 80 || s.isRecommended);
    else if (filter === 'buy') filtered = filtered.filter(s => s.score >= 60 || s.isRecommended);
    else if (filter === 'watch') filtered = filtered.filter(s => (s.score >= 40 && s.score < 60) || s.isRecommended);
    renderPool(filtered);
}

function renderPool(items) {
    const el = $('poolList');
    if (!items || !items.length) {
        el.innerHTML = '<div class="pool-loading">暂无匹配股票</div>';
        return;
    }
    el.innerHTML = '';
    items.forEach(s => {
        const d = document.createElement('div');
        d.className = 'pool-item' + (s.code === currentCode ? ' active' : '');
        d.dataset.code = s.code;

        const scoreClass = s.score >= 80 ? 'pool-score-high' : (s.score >= 60 ? 'pool-score-mid' : 'pool-score-low');
        let signalStr = '';
        if (s.inTrend) signalStr += '<span class="pool-tag t-trend">趋</span>';
        if (s.inBuy) signalStr += '<span class="pool-tag t-buy">短</span>';
        if (s.inDaytrade) signalStr += '<span class="pool-tag t-day">T</span>';
        if (s.isRecommended) signalStr += '<span class="pool-tag t-rec">荐</span>';

        let arrTag = '';
        if (s.ma_arrangement === '多头排列') arrTag = '<span class="pool-tag t-arr">多</span>';

        const sign = (s.change_percent || 0) >= 0 ? '+' : '';
        const cls = (s.change_percent || 0) >= 0 ? 'price-up' : 'price-down';

        d.innerHTML =
            '<div class="pool-item-top">' +
                '<span class="pool-name">' + s.name + '</span>' +
                '<span class="pool-code">' + s.code.replace(/^(sh|sz)/,'') + '</span>' +
                '<span class="pool-score ' + scoreClass + '">' + s.score + '</span>' +
            '</div>' +
            '<div class="pool-item-bottom">' +
                '<span class="pool-change ' + cls + '">' + sign + (s.change_percent || 0).toFixed(2) + '%</span>' +
                '<span class="pool-tags">' + signalStr + arrTag + '</span>' +
            '</div>';

        d.addEventListener('click', () => {
            currentCode = s.code;
            $('searchInput').value = s.code;
            loadStock(s.code);
            highlightPoolStock(s.code);
        });
        el.appendChild(d);
    });
}

function highlightPoolStock(code) {
    document.querySelectorAll('.pool-item.active').forEach(e => e.classList.remove('active'));
    const el = document.querySelector('.pool-item[data-code="' + code + '"]');
    if (el) el.classList.add('active');
}

// Sidebar watchlist (uses localStorage)
function updateWatchlistUI(quote) {
    if (!quote || !quote.name) return;
    const list = getWatchlist();
    const inList = list.some(s => s.code === currentCode);
    // We show watchlist in sidebar, no toggle button
    loadSidebarWatchlist();
}

function getWatchlist() {
    try { return JSON.parse(localStorage.getItem('stock_watchlist')) || []; }
    catch(e) { return []; }
}

function loadSidebarWatchlist() {
    const list = getWatchlist();
    const el = $('sidebarWatchlist');
    if (!list.length) {
        el.innerHTML = '<div class="watchlist-empty-sm">暂无自选股</div>';
        return;
    }
    // Fetch current prices
    const codes = list.map(s => s.code);
    fetchJSON('/quote/multi?codes=' + codes.join(',')).then(quotes => {
        el.innerHTML = '';
        list.forEach(item => {
            const q = (quotes || []).find(r => r.code === item.code);
            const d = document.createElement('div');
            d.className = 'pool-item';
            let priceHtml = '', chgHtml = '';
            if (q) {
                const sign = (q.change_percent || 0) >= 0 ? '+' : '';
                const cls = (q.change_percent || 0) >= 0 ? 'price-up' : 'price-down';
                priceHtml = '<span class="pool-change ' + cls + '">¥' + (q.current_price || 0).toFixed(2) + '</span>';
                chgHtml = '<span class="pool-change ' + cls + '">' + sign + (q.change_percent || 0).toFixed(2) + '%</span>';
            }
            d.innerHTML =
                '<div class="pool-item-top">' +
                    '<span class="pool-name">' + item.name + '</span>' +
                    '<span class="pool-code">' + item.code.replace(/^(sh|sz)/,'') + '</span>' +
                    '<button class="pool-wl-remove" data-code="' + item.code + '" title="移除">✕</button>' +
                '</div>' +
                '<div class="pool-item-bottom">' + priceHtml + chgHtml + '</div>';
            d.addEventListener('click', function(e) {
                if (e.target.classList.contains('pool-wl-remove')) return;
                currentCode = item.code;
                $('searchInput').value = item.code;
                loadStock(item.code);
            });
            d.querySelector('.pool-wl-remove').addEventListener('click', function(e) {
                e.stopPropagation();
                const l2 = getWatchlist();
                const idx = l2.findIndex(s => s.code === item.code);
                if (idx >= 0) { l2.splice(idx, 1); localStorage.setItem('stock_watchlist', JSON.stringify(l2)); loadSidebarWatchlist(); }
            });
            el.appendChild(d);
        });
    }).catch(() => { el.innerHTML = '<div class="watchlist-empty-sm">加载失败</div>'; });
}

// ========== Tabbed: 今日荐股 / 隔日交易 ==========
let recTabData = { daily: null, daytrade: null };

async function loadRecTab() {
    const loading = $('recTabLoading');
    if (loading) loading.style.display = 'inline';
    try {
        const [daily, daytrade] = await Promise.all([
            fetchJSON('/recommendation'),
            fetchJSON('/ranking/day-trade?limit=5')
        ]);
        recTabData.daily = daily;
        recTabData.daytrade = daytrade;
        renderRecTabContent();
    } catch(e) { /* silent */ }
    finally { if (loading) loading.style.display = 'none'; }
}

function renderRecTabContent() {
    const activeTab = document.querySelector('.rec-tab.active');
    const tab = activeTab ? activeTab.dataset.tab : 'daily';
    const content = $('recTabContent');
    if (!content) return;
    if (tab === 'daily') renderRecDaily(content);
    else renderRecDayTrade(content);
}

function renderRecDaily(content) {
    const recs = recTabData.daily;
    if (!recs || !recs.length) { content.innerHTML = '<div class="pool-loading">暂无荐股数据</div>'; return; }

    let html = '';
    recs.forEach(function(rec, idx) {
        const sign = (rec.change_percent || 0) >= 0 ? '+' : '';
        const cls = (rec.change_percent || 0) >= 0 ? 'price-up' : 'price-down';
        let ratingCls = 'sdr-hold';
        if (rec.rating === '强烈推荐') ratingCls = 'sdr-strong';
        else if (rec.rating === '推荐') ratingCls = 'sdr-buy';
        else if (rec.rating === '关注') ratingCls = 'sdr-watch';
        let riskTag = '';
        if (rec.risk_level === '低') riskTag = '<span class="sdr-risk sdr-risk-low">低</span>';
        else if (rec.risk_level === '中') riskTag = '<span class="sdr-risk sdr-risk-mid">中</span>';
        else if (rec.risk_level === '高') riskTag = '<span class="sdr-risk sdr-risk-high">高</span>';

        html +=
            '<div class="sdr-card" onclick="quickSwitch(\'' + rec.code + '\')">' +
                '<div class="sdr-row">' +
                    '<span class="sdr-rank">#' + (idx + 1) + '</span>' +
                    '<div class="sdr-name">' + rec.name + '</div>' +
                    '<div class="sdr-code">' + rec.code.replace(/^(sh|sz)/,'') + '</div>' +
                    '<div class="sdr-rating ' + ratingCls + '">' + rec.rating + '</div>' + riskTag +
                '</div>' +
                '<div class="sdr-row">' +
                    '<span class="sdr-price ' + cls + '">¥' + (rec.current_price || 0).toFixed(2) + '</span>' +
                    '<span class="sdr-change ' + cls + '">' + sign + (rec.change_percent || 0).toFixed(2) + '%</span>' +
                    '<span class="sdr-score">' + rec.total_score + '分</span>' +
                '</div>' +
                (rec.trend_assessment ? '<div class="sdr-trend">' + rec.trend_assessment.split('，')[0] + '</div>' : '') +
            '</div>';
    });
    content.innerHTML = html;

    const badge = $('dailyRating');
    if (badge && recs[0]) {
        let topCls = 'sdr-hold';
        if (recs[0].rating === '强烈推荐') topCls = 'sdr-strong';
        else if (recs[0].rating === '推荐') topCls = 'sdr-buy';
        else if (recs[0].rating === '关注') topCls = 'sdr-watch';
        badge.textContent = '今日荐股 #1 ' + recs[0].name + ' ' + recs[0].rating;
        badge.className = 'daily-rating ' + topCls;
    }
}

function renderRecDayTrade(content) {
    const items = recTabData.daytrade;
    if (!items || !items.length) { content.innerHTML = '<div class="pool-loading">暂无隔日交易数据</div>'; return; }

    let html = '';
    items.forEach(function(item, idx) {
        const sign = (item.change_percent || 0) >= 0 ? '+' : '';
        const cls = (item.change_percent || 0) >= 0 ? 'price-up' : 'price-down';
        const rankColor = idx === 0 ? '#f8a430' : (idx === 1 ? '#8b949e' : (idx === 2 ? '#ab7df8' : '#484f58'));

        html +=
            '<div class="sdr-card sdr-card-daytrade" onclick="quickSwitch(\'' + item.code + '\')">' +
                '<div class="sdr-row">' +
                    '<span class="sdr-rank" style="color:' + rankColor + '">#' + (idx + 1) + '</span>' +
                    '<div class="sdr-name">' + item.name + '</div>' +
                    '<div class="sdr-code">' + item.code.replace(/^(sh|sz)/,'') + '</div>' +
                    '<span class="sdr-score">' + item.score + '分</span>' +
                '</div>' +
                '<div class="sdr-row">' +
                    '<span class="sdr-price ' + cls + '">¥' + (item.current_price || 0).toFixed(2) + '</span>' +
                    '<span class="sdr-change ' + cls + '">' + sign + (item.change_percent || 0).toFixed(2) + '%</span>' +
                    (item.volume_ratio ? '<span style="font-size:10px;color:#484f58;margin-left:auto;">量比' + item.volume_ratio.toFixed(2) + '</span>' : '') +
                '</div>' +
                '<div class="sdr-trend">' +
                    (item.macd_status ? 'MACD' + item.macd_status : '') +
                    (item.kdj_status && item.kdj_status !== '--' ? ' | KDJ' + item.kdj_status : '') +
                    (item.ma_arrangement ? ' | ' + item.ma_arrangement : '') +
                '</div>' +
            '</div>';
    });
    content.innerHTML = html;
}

// ========== Market Overview ==========
let _marketSectors = null;
let _marketHotStocks = null;

async function loadMarketOverview() {
    try {
        const data = await fetchJSON('/market/overview');
        if (!data) return;
        renderMarketIndices(data.indices);
        renderMarketTemperature(data.market_temperature, data.temperature_label, data.advance_count, data.decline_count, data.advance_decline_ratio);
        _marketSectors = data.sector_hotspots;
        _marketHotStocks = data.hot_stocks;
        renderMarketSubTab();
    } catch(e) { /* silent */ }
}

function renderMarketIndices(indices) {
    const el = $('marketIndices');
    if (!indices || !indices.length) { el.innerHTML = ''; return; }
    el.innerHTML = indices.map(function(idx) {
        const sign = idx.change_percent >= 0 ? '+' : '';
        const cls = idx.change_percent >= 0 ? 'price-up' : 'price-down';
        return '<div class="mi-item"><span class="mi-name">' + idx.name + '</span><span class="mi-price">' + idx.current_price.toFixed(2) + '</span><span class="mi-change ' + cls + '">' + sign + idx.change_percent.toFixed(2) + '%</span></div>';
    }).join('');
}

function renderMarketTemperature(temp, label, adv, dec, ratio) {
    $('marketTemp').innerHTML = '<div class="mt-bar"><div class="mt-fill" style="width:' + temp + '%"></div></div>' +
        '<div class="mt-info"><span class="mt-temp">' + temp + '°C ' + label + '</span><span class="section-tip" style="margin-left:0;">?<span class="tip-popup"><span class="tip-title">🌡️ 大盘温度说明</span><span class="tip-body"><b>功能：</b>综合评估市场整体热度<br><b>算法：</b>涨跌比(40%) + 指数涨幅(30%) + 强势股占比(30%)<br><b>冰点(0-20)：</b>市场极度低迷，普跌行情<br><b>低温(20-40)：</b>偏弱，多数个股下跌<br><b>常温(40-60)：</b>均衡，涨跌互现<br><b>温热(60-80)：</b>偏强，赚钱效应较好<br><b>高温(80-90)：</b>市场过热，注意回调风险<br><b>沸点(90-100)：</b>极端亢奋，警惕见顶</span></span></span><span class="mt-ad">↑' + adv + ' ↓' + dec + '</span></div>';
}

function renderMarketSubTab() {
    const activeTab = document.querySelector('.mstab.active');
    const tab = activeTab ? activeTab.dataset.mstab : 'sectors';
    const el = $('marketSubBody');
    if (tab === 'sectors') {
        if (!_marketSectors || !_marketSectors.length) { el.innerHTML = '<div class="market-empty">暂无数据</div>'; return; }
        el.innerHTML = _marketSectors.slice(0, 5).map(function(s) {
            const cls = s.avg_change_percent >= 0 ? 'price-up' : 'price-down';
            const sign = s.avg_change_percent >= 0 ? '+' : '';
            return '<div class="ms-item"><span class="ms-name">' + s.sector_name + '</span><span class="ms-change ' + cls + '">' + sign + s.avg_change_percent.toFixed(2) + '%</span><span class="ms-count">涨' + s.advance_count + '/' + s.total_count + '</span></div>';
        }).join('');
    } else {
        if (!_marketHotStocks || !_marketHotStocks.length) { el.innerHTML = '<div class="market-empty">暂无数据</div>'; return; }
        el.innerHTML = _marketHotStocks.slice(0, 5).map(function(s) {
            const sign = s.change_percent >= 0 ? '+' : '';
            const cls = s.change_percent >= 0 ? 'price-up' : 'price-down';
            return '<div class="mh-item"><span class="mh-name">' + s.name + '</span><span class="mh-change ' + cls + '">' + sign + s.change_percent.toFixed(2) + '%</span><span class="mh-sector">' + s.sector + '</span></div>';
        }).join('');
    }
}

// ========== Render: Quote Header ==========
function renderQuote(q) {
    $('stockName').textContent = q.name;
    $('stockCode').textContent = q.code;
    $('marketBadge').textContent = q.market || (q.code.startsWith('sh') ? 'SH' : 'SZ');
    const cp = q.change_percent || 0, pc = q.price_change || 0;
    const sign = cp >= 0 ? '+' : '';
    const cls = cp >= 0 ? 'price-up' : 'price-down';
    $('currentPrice').textContent = '¥' + fmtPrice(q.current_price);
    $('currentPrice').className = 'current-price ' + cls;
    $('change').textContent = sign + pc.toFixed(2);
    $('change').className = 'change ' + cls;
    $('changePercent').textContent = '(' + sign + cp.toFixed(2) + '%)';
    $('changePercent').className = 'change-percent ' + cls;
    $('yesterdayClose').textContent = fmtPrice(q.yesterday_close);
    $('openPrice').textContent = fmtPrice(q.open_price);
    $('highPrice').textContent = fmtPrice(q.high);
    $('lowPrice').textContent = fmtPrice(q.low);
    $('volumeInfo').textContent = fmtVolume(q.volume);
    $('amountInfo').textContent = fmtAmount(q.amount);
    const ts = q.timestamp;
    if (ts && ts.length >= 14) {
        $('timeInfo').textContent = ts.slice(0,4)+'-'+ts.slice(4,6)+'-'+ts.slice(6,8)+' '+ts.slice(8,10)+':'+ts.slice(10,12)+':'+ts.slice(12,14);
    } else $('timeInfo').textContent = '--';
    $('quoteHeader').className = 'quote-header ' + (cp >= 0 ? 'price-up' : 'price-down');
    const dot = $('freshnessDot'), txt = $('freshnessText');
    if (dot) {
        const n = new Date(), h = n.getHours();
        const inMarket = (h >= 9 && h < 15) || (h === 9 && n.getMinutes() >= 30);
        dot.className = 'freshness-dot' + (inMarket ? '' : ' stale');
        txt.textContent = inMarket ? '实时' : '盘后';
    }
}

// ========== Render: Stats Bar (compact) ==========
function renderStatsBar(q) {
    const items = [
        { label: '换手率', val: q.turnover_rate != null ? q.turnover_rate + '%' : '--', cls: '' },
        { label: '量比', val: q.volume_ratio != null ? q.volume_ratio.toFixed(2) : '--', cls: '' },
        { label: '振幅', val: q.amplitude != null ? q.amplitude + '%' : '--', cls: '' },
        { label: '市盈率', val: q.pe_ratio != null ? q.pe_ratio.toFixed(2) : '--', cls: '' },
        { label: '总市值', val: fmtMarketCap(q.market_cap), cls: '' },
        { label: '成交额', val: fmtAmount(q.amount), cls: '' },
    ];
    $('statsBar').innerHTML = items.map(i => '<span class="stat-bar-item"><span class="stat-bar-label">' + i.label + '</span><span class="stat-bar-val">' + i.val + '</span></span>').join('');
}

// ========== Render: Chart ==========
function renderChart(history, quote, analysis) {
    if (!history || !history.length) return;
    const labels = history.map(h => { const d = h.date; return d.length >= 10 ? d.slice(5) : d; });
    const closeData = history.map(h => h.close);
    const dates = history.map(h => h.date);
    const ma5 = computeMA(closeData, 5);
    const ma10 = computeMA(closeData, 10);
    const ma20 = computeMA(closeData, 20);

    const ctx = document.getElementById('priceChart').getContext('2d');
    if (priceChart) priceChart.destroy();

    priceChart = new Chart(ctx, {
        type: 'line',
        data: {
            labels: labels,
            datasets: [
                { label: '收盘价', data: closeData, borderColor: '#f0f6fc', backgroundColor: 'rgba(240,246,252,0.08)', borderWidth: 2, pointRadius: 0, pointHitRadius: 10, tension: 0.1, fill: true, yAxisID: 'y' },
                { label: 'MA5', data: ma5, borderColor: '#d29922', borderWidth: 1.5, pointRadius: 0, tension: 0.1, yAxisID: 'y' },
                { label: 'MA10', data: ma10, borderColor: '#58a6ff', borderWidth: 1.5, pointRadius: 0, tension: 0.1, yAxisID: 'y' },
                { label: 'MA20', data: ma20, borderColor: '#f85149', borderWidth: 1.5, pointRadius: 0, tension: 0.1, yAxisID: 'y' }
            ]
        },
        options: {
            responsive: true, maintainAspectRatio: false,
            interaction: { intersect: false, mode: 'index' },
            plugins: {
                legend: { display: true, labels: { color: '#8b949e', boxWidth: 12, padding: 12, font: { size: 11 } } },
                tooltip: {
                    backgroundColor: '#161b22', borderColor: '#30363d', borderWidth: 1,
                    titleColor: '#c9d1d9', bodyColor: '#f0f6fc', padding: 10, cornerRadius: 6,
                    callbacks: {
                        title: function(items) { const idx = items[0].dataIndex; return dates[idx] || items[0].label; },
                        label: function(ctx) { return ctx.dataset.label + ': ¥' + ctx.parsed.y.toFixed(2); }
                    }
                }
            },
            scales: {
                x: { grid: { color: 'rgba(48,54,61,0.3)', drawBorder: false }, ticks: { color: '#8b949e', maxTicksLimit: 10, font: { size: 10 } } },
                y: { position: 'right', grid: { color: 'rgba(48,54,61,0.3)', drawBorder: false }, ticks: { color: '#8b949e', font: { size: 10 }, callback: v => '¥' + v.toFixed(2) } }
            }
        }
    });
}

function computeMA(data, period) {
    const r = [];
    for (let i = 0; i < data.length; i++) {
        if (i < period - 1) { r.push(null); continue; }
        let s = 0; for (let j = i - period + 1; j <= i; j++) s += data[j];
        r.push(s / period);
    }
    return r;
}

// ========== Render: Info Panel (Financial + Indicators) ==========
function renderInfoPanel(quote, analysis) {
    const ti = analysis.indicators || {};
    const grid = $('infoGrid');
    const items = [
        { l: '市盈率(PE)', v: quote.pe_ratio != null ? quote.pe_ratio.toFixed(2) : '--', c: '' },
        { l: '市净率(PB)', v: quote.pb_ratio != null ? quote.pb_ratio.toFixed(2) : '--', c: '' },
        { l: '总市值', v: fmtMarketCap(quote.market_cap), c: '' },
        { l: '换手率', v: quote.turnover_rate != null ? quote.turnover_rate + '%' : '--', c: '' },
        { l: '量比', v: quote.volume_ratio != null ? quote.volume_ratio.toFixed(2) : '--', c: '' },
        { l: '振幅', v: quote.amplitude != null ? quote.amplitude + '%' : '--', c: '' },
        { l: '均线排列', v: ti.ma_arrangement || '--', c: ti.ma_arrangement === '多头排列' ? 'price-up' : (ti.ma_arrangement === '空头排列' ? 'price-down' : '') },
        { l: 'RSI(6)', v: ti.rsi6 != null ? ti.rsi6.toFixed(1) : '--', c: ti.rsi6 != null ? (ti.rsi6 > 70 ? 'price-down' : (ti.rsi6 < 30 ? 'price-up' : '')) : '' },
        { l: 'MACD柱', v: ti.macd ? ti.macd.histogram.toFixed(2) : '--', c: ti.macd ? (ti.macd.histogram >= 0 ? 'price-up' : 'price-down') : '' },
        { l: 'SuperTrend', v: ti.super_trend === 'up' ? '向上 ↗' : (ti.super_trend === 'down' ? '向下 ↘' : '--'), c: ti.super_trend === 'up' ? 'price-up' : (ti.super_trend === 'down' ? 'price-down' : '') },
        { l: 'CCI(20)', v: ti.cci_20 != null ? ti.cci_20.toFixed(1) : '--', c: ti.cci_20 != null ? (ti.cci_20 > 100 ? 'price-down' : (ti.cci_20 < -100 ? 'price-up' : '')) : '' },
        { l: 'WR(10)', v: ti.wr_10 != null ? ti.wr_10.toFixed(1) : '--', c: ti.wr_10 != null ? (ti.wr_10 > 80 ? 'price-up' : (ti.wr_10 < 20 ? 'price-down' : '')) : '' },
        { l: 'OBV趋势', v: ti.obv_trend === 'rising' ? '向上 ↗' : (ti.obv_trend === 'falling' ? '向下 ↘' : '--'), c: ti.obv_trend === 'rising' ? 'price-up' : (ti.obv_trend === 'falling' ? 'price-down' : '') },
        { l: '价格>MA60', v: ti.price_above_ma60 ? '是 ✅' : '否 ❌', c: ti.price_above_ma60 ? 'price-up' : 'price-down' },
    ];
    grid.innerHTML = items.map(i => '<div class="info-item"><span class="info-label">' + i.l + '</span><span class="info-value ' + i.c + '">' + i.v + '</span></div>').join('');
}

// ========== Render: Signals Compact (in info panel) ==========
function renderSignalsCompact(analysis) {
    if (!analysis.signals || !analysis.signals.length) { $('signalsCompact').innerHTML = '<div style="color:#484f58;font-size:12px;text-align:center;padding:8px;">暂无信号</div>'; return; }
    const signals = analysis.signals;
    const buyCount = (analysis.buySignalCount || 0);
    const sellCount = (analysis.sellSignalCount || 0);
    const suggestion = analysis.suggestion || '建议观望';
    let cls = 'hold';
    if (suggestion.includes('买入')) cls = 'buy';
    else if (suggestion.includes('卖出')) cls = 'sell';

    let html = '<div class="signals-compact-header ' + cls + '">' +
        '<span class="sc-suggestion">' + suggestion + '</span>' +
        '<span class="sc-count">▲' + buyCount + ' ▼' + sellCount + '</span>' +
        '</div><div class="signals-compact-list">';
    signals.slice(0, 8).forEach(s => {
        const icon = s.type === 'BUY' ? '▲' : (s.type === 'SELL' ? '▼' : '◆');
        const tCls = s.type === 'BUY' ? 'sc-buy' : (s.type === 'SELL' ? 'sc-sell' : 'sc-neutral');
        html += '<div class="sc-item ' + tCls + '"><span class="sc-icon">' + icon + '</span><span class="sc-desc">' + s.description + '</span></div>';
    });
    html += '</div>';
    $('signalsCompact').innerHTML = html;
}

// ========== Render: Decision Board (replaces old advice panel) ==========
function renderAdvicePanel(db) {
    if (!db || !db.suggestion) {
        $('adviceContent').innerHTML = '<div class="advice-placeholder">暂无数据</div>';
        return;
    }

    // Determine overall tone
    const score = db.confidence_score || 0;
    let toneCls = 'db-tone-neutral', toneLabel = '观望';
    if (score >= 70) { toneCls = 'db-tone-strong'; toneLabel = '积极'; }
    else if (score >= 50) { toneCls = 'db-tone-buy'; toneLabel = '偏多'; }
    else if (score >= 30) { toneCls = 'db-tone-caution'; toneLabel = '谨慎'; }

    let html = '';

    // ===== 1. Conclusion Banner =====
    html += '<div class="db-conclusion ' + toneCls + '">' +
        '<div class="db-conclusion-left">' +
            '<div class="db-suggestion">' + db.suggestion + '</div>' +
            '<div class="db-summary">' + (db.summary || '') + '</div>' +
        '</div>' +
        '<div class="db-conclusion-right">' +
            '<div class="db-score-ring">' +
                '<svg width="64" height="64" viewBox="0 0 64 64">' +
                    '<circle cx="32" cy="32" r="28" fill="none" stroke="#21262d" stroke-width="4"/>' +
                    '<circle cx="32" cy="32" r="28" fill="none" stroke="currentColor" stroke-width="4" ' +
                        'stroke-dasharray="' + (2 * Math.PI * 28) + '" ' +
                        'stroke-dashoffset="' + (2 * Math.PI * 28 * (1 - score / 100)) + '" ' +
                        'stroke-linecap="round" transform="rotate(-90 32 32)"/>' +
                    '<text x="32" y="36" text-anchor="middle" fill="currentColor" ' +
                        'font-size="16" font-weight="700">' + score + '</text>' +
                '</svg>' +
                '<div class="db-score-label">信心分</div>' +
            '</div>' +
        '</div>' +
    '</div>';

    // ===== 2. Tag Cloud =====
    if (db.tags && db.tags.length) {
        html += '<div class="db-section"><div class="db-section-title">信号标签<span class="section-tip" style="margin-left:auto;">?<span class="tip-popup"><span class="tip-title">🏷️ 信号标签说明</span><span class="tip-body"><b>功能：</b>技术形态的快速标签化摘要<br><b>颜色：</b><span style="color:#3fb950;">绿色=看多信号</span> <span style="color:#f85149;">红色=看空信号</span> 灰色=中性<br><b>来源：</b>均线排列、MACD金叉/死叉、RSI超买/超卖、KDJ、CCI等<br><b>使用：</b>综合多个标签判断当前市场整体偏向</span></span></span></div><div class="db-tag-cloud">';
        db.tags.forEach(function(t) {
            var tCls = 'db-tag';
            if (t.category === 'bullish') tCls += ' db-tag-bull';
            else if (t.category === 'bearish') tCls += ' db-tag-bear';
            else tCls += ' db-tag-neutral';
            html += '<span class="' + tCls + '">' + t.text + '</span>';
        });
        html += '</div></div>';
    }

    // ===== 3. Dimension Scores =====
    if (db.dimensions) {
        html += '<div class="db-section"><div class="db-section-title">指标证据<span class="section-tip" style="margin-left:auto;">?<span class="tip-popup"><span class="tip-title">📊 指标证据说明</span><span class="tip-body"><b>功能：</b>四个维度量化评分（0-100），评估市场状态<br><b>趋势：</b>均线排列、EMA交叉、SuperTrend方向，判断大方向<br><b>动能：</b>MACD、RSI、CCI、KDJ、WR，判断短期动力<br><b>量能：</b>成交量变化、OBV趋势、换手率，判断资金参与度<br><b>空间：</b>布林带位置、距MA60幅度，判断涨跌空间<br><b>解读：</b>≥70良好  45-69中等  &lt;45需警惕</span></span></span></div>';
        var dimKeys = ['趋势', '动能', '量能', '空间'];
        var dimIcons = {'趋势':'📈', '动能':'⚡', '量能':'💧', '空间':'📐'};
        dimKeys.forEach(function(k) {
            var v = db.dimensions[k];
            if (v === undefined) return;
            var barCls = v >= 70 ? 'db-bar-high' : (v >= 45 ? 'db-bar-mid' : 'db-bar-low');
            var detail = (db.dimension_details || {})[k] || '';
            html += '<div class="db-dim-row">' +
                '<span class="db-dim-label">' + (dimIcons[k] || '') + ' ' + k + '</span>' +
                '<div class="db-dim-bar-track"><div class="db-dim-bar-fill ' + barCls + '" style="width:' + v + '%"></div></div>' +
                '<span class="db-dim-val">' + v + '</span>' +
            '</div>';
            if (detail) {
                html += '<div class="db-dim-detail">' + detail + '</div>';
            }
        });
        html += '</div>';
    }

    // ===== 4. Trade Script Card =====
    var ts = db.trade_script;
    if (ts) {
        html += '<div class="db-section"><div class="db-section-title">交易指令<span class="section-tip" style="margin-left:auto;">?<span class="tip-popup"><span class="tip-title">💰 交易指令说明</span><span class="tip-body"><b>功能：</b>具体的买卖操作建议，辅助决策执行<br><b>买入区间：</b>建议的建仓价格范围，在此区间内分批入场<br><b>仓位策略：</b>激进（较高仓位）和稳健（较低仓位）两种方案<br><b>止损位：</b>触发止损即离场，控制单笔最大亏损<br><b>止盈T1/T2：</b>分批止盈目标，T1为第一目标，T2为第二目标<br><b>动态风控：</b>随价格上涨逐步上移止损，锁定浮动盈利</span></span></span></div>';

        // Entry type badge
        html += '<div class="db-entry-badge">' + (ts.entry_type || '分批进场') + '</div>';

        // Entry range
        if (ts.entry_range_low && ts.entry_range_high) {
            html += '<div class="db-trade-row"><span class="db-trade-label">买入区间</span>' +
                '<span class="db-trade-val db-val-bull">¥' + ts.entry_range_low.toFixed(2) + ' ~ ¥' + ts.entry_range_high.toFixed(2) + '</span></div>';
        }

        // Position strategy
        if (ts.position_aggressive) {
            html += '<div class="db-trade-row"><span class="db-trade-label">激进策略</span>' +
                '<span class="db-trade-val-sm">' + ts.position_aggressive + '</span></div>';
        }
        if (ts.position_conservative) {
            html += '<div class="db-trade-row"><span class="db-trade-label">稳健策略</span>' +
                '<span class="db-trade-val-sm">' + ts.position_conservative + '</span></div>';
        }

        // Stop loss
        if (ts.stop_loss) {
            var slPct = ts.stop_loss_percent ? '(' + ts.stop_loss_percent + '%)' : '';
            html += '<div class="db-trade-row"><span class="db-trade-label">止损位</span>' +
                '<span class="db-trade-val db-val-bear">¥' + ts.stop_loss.toFixed(2) + ' ' + slPct + '</span>' +
                '<span class="db-trade-hint">' + (ts.stop_loss_reason || '') + '</span></div>';
        }

        // Take profit
        if (ts.take_profit_first) {
            html += '<div class="db-trade-row"><span class="db-trade-label">止盈T1</span>' +
                '<span class="db-trade-val db-val-profit">¥' + ts.take_profit_first.toFixed(2) + '</span>' +
                '<span class="db-trade-hint">' + (ts.take_profit_first_reason || '') + '</span></div>';
        }
        if (ts.take_profit_second) {
            html += '<div class="db-trade-row"><span class="db-trade-label">止盈T2</span>' +
                '<span class="db-trade-val db-val-profit">¥' + ts.take_profit_second.toFixed(2) + '</span>' +
                '<span class="db-trade-hint">' + (ts.take_profit_second_reason || '') + '</span></div>';
        }

        // Dynamic stop
        if (ts.dynamic_stop) {
            html += '<div class="db-trade-row db-dynamic-stop"><span class="db-trade-label">动态风控</span>' +
                '<span class="db-trade-val-sm">' + ts.dynamic_stop + '</span></div>' +
                '<div class="db-dynamic-detail">' + (ts.dynamic_stop_detail || '') + '</div>';
        }

        // Key levels
        if (ts.key_levels && ts.key_levels.length) {
            html += '<div class="db-section" style="margin-top:8px;"><div class="db-section-title" style="font-size:11px;">关键位<span class="section-tip" style="margin-left:auto;">?<span class="tip-popup"><span class="tip-title">🎯 关键位说明</span><span class="tip-body"><b>功能：</b>展示关键支撑位和阻力位，辅助买卖决策<br><b>🟢 支撑位：</b>价格下方的技术支撑，可作为买入参考或止损参考<br><b>🔴 阻力位：</b>价格上方的技术压力，突破则看多，受阻则减仓<br><b>来源：</b>MA均线系统、布林带上下轨、近期高低点<br><b>使用：</b>支撑位附近可考虑低吸，阻力位附近注意减仓</span></span></span></div>';
            html += '<div class="db-levels-grid">';
            ts.key_levels.forEach(function(lvl) {
                var lvlCls = lvl.type === 'support' ? 'db-level-supp' : 'db-level-res';
                var lvlIcon = lvl.type === 'support' ? '🟢' : '🔴';
                html += '<div class="db-level-item ' + lvlCls + '">' +
                    '<span class="db-level-icon">' + lvlIcon + '</span>' +
                    '<span class="db-level-label">' + lvl.label + '</span>' +
                    '<span class="db-level-price">¥' + lvl.price.toFixed(2) + '</span>' +
                '</div>';
            });
            html += '</div></div>';
        }

        html += '</div>'; // end trade section
    }

    // ===== 5. Historical Performance =====
    var hist = db.history;
    if (hist) {
        html += '<div class="db-section"><div class="db-section-title">历史回测<span class="section-tip" style="margin-left:auto;">?<span class="tip-popup"><span class="tip-title">📜 历史回测说明</span><span class="tip-body"><b>功能：</b>基于复盘日志的历史交易统计，评估策略效果<br><b>交易次数：</b>记录的总交易笔数，越多统计意义越大<br><b>盈利次数：</b>以止盈结束的交易数量<br><b>胜率：</b>盈利次数/总次数×100%，反映策略有效性<br><b>均收益：</b>每笔交易的平均收益率（含止盈和止损）<br><b>注意：</b>历史表现不代表未来结果，仅供参考</span></span></span></div>';
        html += '<div class="db-hist-row">' +
            '<div class="db-hist-stat"><span class="db-hist-num">' + hist.total_signals + '</span><span class="db-hist-lbl">交易次数</span></div>' +
            '<div class="db-hist-stat"><span class="db-hist-num db-hist-win">' + hist.winning_signals + '</span><span class="db-hist-lbl">盈利次数</span></div>' +
            '<div class="db-hist-stat"><span class="db-hist-num">' + hist.win_rate + '%</span><span class="db-hist-lbl">胜率</span></div>' +
            '<div class="db-hist-stat"><span class="db-hist-num">' + hist.avg_return + '%</span><span class="db-hist-lbl">均收益</span></div>' +
            '</div>';
        if (hist.sample_text) {
            html += '<div class="db-hist-sample">' + hist.sample_text + '</div>';
        }
        html += '</div>';
    }

    // ===== 6. Action button =====
    html += '<div class="advice-action"><button class="advice-buy-btn" onclick="quickAddReview(\'' + currentCode + '\')">📝 记入复盘日志</button></div>';

    $('adviceContent').innerHTML = html;
}

// ========== Review Log ==========
function toggleReviewPanel() {
    const panel = $('reviewLogPanel');
    panel.classList.toggle('show');
    if (panel.classList.contains('show')) loadReviewLog();
}

function hideReviewPanel() { $('reviewLogPanel').classList.remove('show'); }

async function loadReviewLog() {
    const body = $('reviewLogBody');
    try {
        const entries = await fetchJSON('/review-log?limit=20');
        if (!entries || !entries.length) { body.innerHTML = '<div class="review-log-empty">暂无记录</div>'; return; }
        body.innerHTML = '';
        entries.forEach(e => {
            const d = document.createElement('div');
            d.className = 'review-entry';
            const pnl = e.pnl_percent != null ? (e.pnl_percent >= 0 ? '+' + e.pnl_percent + '%' : e.pnl_percent + '%') : '--';
            const pnlCls = e.pnl_percent != null ? (e.pnl_percent >= 0 ? 'price-up' : 'price-down') : '';
            let resultBadge = '';
            if (e.result === '止盈') resultBadge = '<span class="review-result tag-bull">止盈</span>';
            else if (e.result === '止损') resultBadge = '<span class="review-result tag-bear">止损</span>';
            else if (e.result === '持有中') resultBadge = '<span class="review-result tag-neutral">持有</span>';
            else resultBadge = '<span class="review-result" style="color:#8b949e">待记录</span>';

            d.innerHTML =
                '<div class="review-entry-top">' +
                    '<span class="review-name" onclick="quickSwitch(\'' + e.code + '\')">' + e.name + '</span>' +
                    '<span class="review-code">' + e.code.replace(/^(sh|sz)/,'') + '</span>' +
                    '<span class="review-date">' + (e.date || '') + '</span>' +
                    resultBadge +
                    '<button class="review-del" data-id="' + e.id + '" title="删除">✕</button>' +
                '</div>' +
                '<div class="review-entry-bottom">' +
                    '<span>入场: ¥' + (e.entry_price ? e.entry_price.toFixed(2) : '--') + '</span>' +
                    '<span class="' + pnlCls + '">盈亏: ' + pnl + '</span>' +
                    (e.notes ? '<span style="color:#8b949e;font-size:11px;">' + e.notes + '</span>' : '') +
                '</div>';
            d.querySelector('.review-del').addEventListener('click', function(ev) {
                ev.stopPropagation();
                const id = this.dataset.id;
                fetch(API + '/review-log/' + id, { method: 'DELETE' }).then(() => loadReviewLog());
            });
            // Click entry to set result
            d.addEventListener('dblclick', function() {
                const r = prompt('记录结果: 止盈 / 止损 / 持有中 / 待记录', e.result);
                if (r && ['止盈','止损','持有中','待记录'].includes(r)) {
                    const exitP = r === '止盈' || r === '止损' ? prompt('出场价格:') : null;
                    const params = new URLSearchParams({ result: r });
                    if (exitP) params.append('exitPrice', exitP);
                    fetch(API + '/review-log/' + e.id + '?' + params.toString(), { method: 'PUT' }).then(() => loadReviewLog());
                }
            });
            body.appendChild(d);
        });
    } catch(e) { body.innerHTML = '<div class="review-log-empty">加载失败</div>'; }
}

async function addReviewEntry() {
    if (!currentCode) return;
    hideReviewPanel();
    try {
        await fetch(API + '/review-log?code=' + currentCode + '&notes=',
            { method: 'POST' });
        loadReviewLog();
        $('reviewLogPanel').classList.add('show');
    } catch(e) { alert('记录失败'); }
}

function quickAddReview(code) {
    if (!code) return;
    fetch(API + '/review-log?code=' + code + '&notes=基于信号买入', { method: 'POST' })
        .then(r => r.json())
        .then(e => {
            showToast('已记录 ' + e.name + ' @ ¥' + (e.entry_price || 0).toFixed(2));
            loadReviewLog();
        })
        .catch(() => showToast('记录失败'));
}

function quickSwitch(code) {
    currentCode = code;
    $('searchInput').value = code;
    loadStock(code);
}

// ========== Toast ==========
let toastTimer;

function showToast(msg) {
    let t = $('toast');
    if (!t) {
        t = document.createElement('div');
        t.id = 'toast'; t.className = 'toast';
        document.body.appendChild(t);
    }
    clearTimeout(toastTimer);
    t.textContent = msg;
    t.classList.add('show');
    toastTimer = setTimeout(() => t.classList.remove('show'), 2500);
}

// ========== Utilities ==========
function $(id) { return document.getElementById(id); }

function updateHeaderTime() {
    const el = $('headerTime');
    if (!el) return;
    const n = new Date();
    el.textContent = n.toLocaleString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false }).replace(/\//g, '-');
}

function showError(msg) {
    $('error').classList.remove('hidden');
    $('error').querySelector('.error-text').textContent = msg;
    $('error').querySelector('.retry-btn').onclick = () => loadStock(currentCode);
}

function hideError() { $('error').classList.add('hidden'); }

function fmtPrice(v) { return v != null ? v.toFixed(2) : '--'; }
function fmtVolume(v) { if (v == null || v === 0) return '--'; if (v >= 10000) return (v / 10000).toFixed(2) + '万手'; return v.toLocaleString() + '手'; }
function fmtAmount(v) { if (v == null || v === 0) return '--'; if (v >= 100000000) return (v / 100000000).toFixed(2) + '亿'; if (v >= 10000) return (v / 10000).toFixed(2) + '万'; return v.toLocaleString(); }
function fmtMarketCap(v) { if (v == null || v === 0) return '--'; if (v >= 10000) return (v / 10000).toFixed(2) + '万亿'; return v.toFixed(2) + '亿'; }

document.addEventListener('DOMContentLoaded', init);
