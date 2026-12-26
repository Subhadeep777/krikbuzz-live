"use strict";

/* ==========================================
   KRIKBUZZ LIVE - FRONTEND APPLICATION
========================================== */

const API_BASE = "/api";

const TOKEN_KEY = "krikbuzz_token";
const USER_KEY = "krikbuzz_user";

const CHAT_HISTORY_LIMIT = 50;
const CHAT_MESSAGE_LIMIT = 500;

const $ = id => document.getElementById(id);

const state = {
    matches: [],
    filter: "ALL",
    matchId: null,
    liveScore: null,
    selectedInnings: null,
    selectedBucket: null,

    token:
        sessionStorage.getItem(TOKEN_KEY) ||
        sessionStorage.getItem("token"),

    user: null,

    commentary: new Map(),

    chatMessages: new Map(),
    chatSubscription: null,
    chatRequest: null,
    chatPosting: null,
    chatReady: false,
    chatLoadError: "",

    predictions: [],
    historyReady: false,
    historyError: "",
    targetKey: "",
    submitting: false,

    stompClient: null,
    subscription: null,
    reconnectTimer: null,

    scoreRequest: null
};

let matchVersion = 0;
let scoreRevision = 0;
let historyVersion = 0;
let leaderboardVersion = 0;
let listVersion = 0;
let askVersion = 0;

let toastTimer;
let lastMatchMarkup = null;

/* ==========================================
   UTILITY FUNCTIONS
========================================== */

function setText(id, value) {
    const element = $(id);

    if (element) {
        element.textContent = value ?? "--";
    }
}

function hide(id, hidden) {
    const element = $(id);

    if (element) {
        element.hidden = hidden;
    }
}

function esc(value) {
    return String(value ?? "").replace(
        /[&<>"']/g,
        char => ({
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        })[char]
    );
}

function decimal(value) {
    return Number(value || 0).toFixed(2);
}

function teamName(team) {
    if (typeof team === "string") {
        return team;
    }

    return team?.name || "--";
}

function formatDate(value) {
    if (!value) return "";

    const date = new Date(value);

    return Number.isNaN(date.getTime())
        ? value
        : date.toLocaleString("en-IN", {
            dateStyle: "medium",
            timeStyle: "short"
        });
}

function showToast(message) {
    setText("toast", message);

    hide("toast", false);

    clearTimeout(toastTimer);

    toastTimer = setTimeout(() => {
        hide("toast", true);
    }, 3500);
}

/* ==========================================
   API REQUEST
========================================== */

async function api(
    path,
    options = {},
    authenticated = false
) {
    const token = state.token;

    const headers = {
        Accept: "application/json",
        ...options.headers
    };

    if (options.body) {
        headers["Content-Type"] = "application/json";
    }

    if (authenticated && token) {
        headers.Authorization = "Bearer " + token;
    }

    const response = await fetch(
        API_BASE + path,
        {
            ...options,
            headers,
            cache: "no-store"
        }
    );

    const raw = await response.text();

    let data = null;

    try {
        data = raw ? JSON.parse(raw) : null;
    } catch {
        data = null;
    }

    if (!response.ok) {

        const error = new Error(
            data?.message ||
            data?.error ||
            `Request failed (${response.status})`
        );

        error.status = response.status;

        if (
            authenticated &&
            response.status === 401 &&
            token === state.token
        ) {
            clearAuth();
        }

        throw error;
    }

    return data;
}

/* ==========================================
   LOAD MATCHES
========================================== */

async function loadMatches() {

    const version = ++listVersion;

    if (!state.matches.length) {

        lastMatchMarkup = null;

        $("matchList").innerHTML = `
            <div class="loading-state">
                Loading matches...
            </div>
        `;
    }

    try {

        const data = await api("/matches?numericOnly=true");

        if (version !== listVersion) return;

        state.matches = Array.isArray(data)
            ? data
            : data?.matches || [];

        syncMatchCard();
        renderMatches();

    } catch (error) {

        if (version !== listVersion) return;

        if (!state.matches.length) {

            $("matchList").innerHTML = `
                <div class="error-state">
                    ${esc(error.message)}
                </div>
            `;

        } else {
            showToast(error.message);
        }
    }
}

/* ==========================================
   SYNCHRONIZE MATCH CARD
========================================== */

function syncMatchCard() {

    const match = state.matches.find(item =>
        Number(item.id) === state.matchId
    );

    if (match && state.liveScore) {

        match.status =
            state.liveScore.status || match.status;

        match.winner =
            state.liveScore.winner ?? match.winner;
    }
}

/* ==========================================
   RENDER MATCH CARDS
========================================== */


const MATCH_PAGE_SIZE = 4;

let matchPageLimit = MATCH_PAGE_SIZE;
let matchPageFilter = null;

function renderMatchHistoryControls(total, shown) {

    const list = $("matchList");

    let controls = $("matchHistoryControls");

    if (!controls) {

        controls = document.createElement("div");

        controls.id = "matchHistoryControls";

        controls.style.cssText =
            "display:flex;align-items:center;justify-content:center;" +
            "flex-wrap:wrap;gap:12px;margin:20px 0 28px;";

        const count = document.createElement("span");

        count.id = "matchHistoryCount";

        count.setAttribute("aria-live", "polite");

        count.style.fontSize = "14px";
        count.style.color = "#64748b";

        const more = document.createElement("button");

        more.id = "showMoreMatches";
        more.type = "button";
        more.className = "btn btn-primary";
        more.textContent = "Show more matches";

        more.setAttribute("aria-controls", "matchList");

        more.addEventListener("click", () => {

            matchPageLimit += MATCH_PAGE_SIZE;

            renderMatches();
        });

        const less = document.createElement("button");

        less.id = "showFewerMatches";
        less.type = "button";
        less.className = "btn";
        less.textContent = "Show fewer";

        less.addEventListener("click", () => {

            matchPageLimit = MATCH_PAGE_SIZE;

            renderMatches();
        });

        controls.append(count, more, less);

        list.insertAdjacentElement("afterend", controls);
    }

    $("matchHistoryCount").textContent =
        "Showing " + shown + " of " + total + " matches";

    $("showMoreMatches").style.display =
        shown < total ? "" : "none";

    $("showFewerMatches").style.display =
        shown > MATCH_PAGE_SIZE ? "" : "none";

    controls.style.display =
        total > MATCH_PAGE_SIZE ? "flex" : "none";
}

function renderMatches() {

    if (matchPageFilter !== state.filter) {

        matchPageFilter = state.filter;

        matchPageLimit = MATCH_PAGE_SIZE;
    }

    const priority = {
        LIVE: 0,
        UPCOMING: 1,
        COMPLETED: 2
    };

    const filtered = state.matches.filter(match =>

        state.filter === "ALL" ||
        match.status === state.filter

    ).sort((a, b) => {

        const statusDifference =
            (priority[a.status] ?? 3) -
            (priority[b.status] ?? 3);

        if (statusDifference !== 0) {
            return statusDifference;
        }

        return (Number(b.id) || 0) -
               (Number(a.id) || 0);
    });

    const matches = filtered.slice(0, matchPageLimit);

    renderMatchHistoryControls(
        filtered.length,
        matches.length
    );


    const html = matches.map(match => {

        const id = Number(match.id);

        const selected = id === state.matchId;

        const score = selected
            ? state.liveScore
            : null;

        const status = match.status || "UPCOMING";

        return `
            <article class="match-card ${selected ? "selected" : ""}">

                <div class="match-card-header">

                    <span class="match-status ${esc(status.toLowerCase())}">
                        ${esc(status)}
                    </span>

                    <span>
                        ${esc(match.matchFormat)}
                    </span>

                </div>

                <div class="match-teams">

                    <div class="match-team">
                        <strong>
                            ${esc(teamName(match.team1))}
                        </strong>
                    </div>

                    <div class="match-team">
                        <strong>
                            ${esc(teamName(match.team2))}
                        </strong>
                    </div>

                </div>

                <p class="match-venue">
                    ${esc(match.venue)}
                </p>

                <p class="match-date">
                    ${esc(formatDate(match.matchDate))}
                </p>

                ${score ? `
                    <p class="match-score">
                        ${esc(
            score.score ??
            (
                (score.totalRuns ?? 0) +
                "/" +
                (score.totalWickets ?? 0)
            )
        )}
                    </p>
                ` : ""}

                ${match.winner ? `
                    <p class="match-result">
                        ${esc(teamName(match.winner))} won
                    </p>
                ` : ""}

                <button
                    class="btn btn-primary full-width"
                    data-match-id="${id}">

                    ${status === "LIVE"
            ? "Watch Live"
            : "View Match"}

                </button>

            </article>
        `;

    }).join("") || `
        <div class="empty-state">
            No matches available.
        </div>
    `;

    if (html !== lastMatchMarkup) {

        $("matchList").innerHTML = html;

        lastMatchMarkup = html;
    }
}

/* ==========================================
   OPEN MATCH CENTRE
========================================== */

async function openMatch(
    matchId,
    scroll = true
) {
    ++matchVersion;

    state.matchId = Number(matchId);

    state.liveScore = null;

    state.selectedInnings = null;

    state.commentary.clear();

    resetChat();

    state.scoreRequest = null;

    askVersion++;

    resetPredictionHistory();

    disconnectSubscription();

    hide("matchCentre", false);

    [
        "liveScore",
        "liveOvers",
        "currentRunRate",
        "battingTeam",
        "matchVenue",
        "matchStatus",
        "matchFormat",
        "extrasInfo"
    ].forEach(id => setText(id, "--"));

    [
        "inningsSummary",
        "inningsTabs",
        "battingTable",
        "bowlingTable",
        "commentaryFeed",
        "matchResult",
        "chatError"
    ].forEach(id => setText(id, ""));

    $("questionInput").value = "";
    $("chatInput").value = "";

    hide("chaseInfo", true);

    setText("matchTitle", "Loading match...");

    setText(
        "latestCommentary",
        "Loading commentary..."
    );

    setText(
        "recentBalls",
        "Waiting for deliveries..."
    );

    setText(
        "aiAnswer",
        "Ask me anything about this match."
    );

    renderChat();

    $("leaderboardTable").innerHTML = `
        <tr>
            <td colspan="3">
                Loading...
            </td>
        </tr>
    `;

    updatePredictionInfo();

    renderMatches();

    subscribeToMatch();

    if (scroll) {

        $("matchCentre").scrollIntoView({
            behavior: "smooth",
            block: "start"
        });
    }

    await Promise.all([
        refreshScore(),
        refreshChat()
    ]);
}

/* ==========================================
   REFRESH LIVE SCORE
========================================== */

async function refreshScore() {

    if (
        state.matchId === null ||
        state.scoreRequest
    ) {
        return;
    }

    const request = {
        id: state.matchId,
        version: matchVersion,
        revision: scoreRevision
    };

    state.scoreRequest = request;

    try {

        const data = await api(
            `/live-scores/match/${request.id}`
        );

        if (
            request.version === matchVersion &&
            request.revision === scoreRevision
        ) {
            updateLiveScore(data);
        }

    } catch (error) {

        if (
            request.version === matchVersion &&
            !state.liveScore
        ) {
            setText(
                "matchTitle",
                "Unable to load match"
            );

            setText(
                "matchResult",
                error.message
            );
        }

    } finally {

        if (state.scoreRequest === request) {
            state.scoreRequest = null;
        }

        if (request.version === matchVersion) {
            refreshPredictionData();
        }
    }
}

/* ==========================================
   UPDATE LIVE SCORE
========================================== */

function updateLiveScore(data) {

    if (!data) return;

    if (
        Number(data.matchId ?? state.matchId) !==
        state.matchId
    ) {
        return;
    }

    const previous = state.liveScore;

    if (previous) {

        const oldNumber = Number(
            previous.currentInningsNumber || 0
        );

        const newNumber = Number(
            data.currentInningsNumber || 0
        );

        if (newNumber < oldNumber) return;

        if (
            newNumber === oldNumber &&
            Number(data.legalBalls || 0) <
            Number(previous.legalBalls || 0)
        ) {
            return;
        }

        if (
            previous.status === "COMPLETED" &&
            data.status !== "COMPLETED"
        ) {
            return;
        }

        if (newNumber === oldNumber) {

            const oldInnings =
                (previous.innings || []).find(i =>
                    Number(i.inningsNumber) === oldNumber
                );

            const newInnings =
                (data.innings || []).find(i =>
                    Number(i.inningsNumber) === newNumber
                );

            if (
                oldInnings?.status === "COMPLETED" &&
                newInnings?.status === "IN_PROGRESS"
            ) {
                return;
            }

            const latestId = score => Math.max(
                0,
                ...(score.recentBalls || []).map(ball =>
                    Number(ball.ballId ?? ball.id ?? 0)
                )
            );

            if (latestId(data) < latestId(previous)) {
                return;
            }
        }

        if (
            oldNumber !== newNumber &&
            state.selectedInnings === oldNumber
        ) {
            state.selectedInnings = newNumber;
        }
    }

    ++scoreRevision;

    state.liveScore = data;

    setText(
        "matchTitle",
        `${teamName(data.team1)} vs ${teamName(data.team2)}`
    );

    setText("matchVenue", data.venue);

    setText("matchStatus", data.status);

    setText("matchFormat", data.matchFormat);

    $("matchStatus").className =
        "match-status " +
        String(data.status || "").toLowerCase();

    setText(
        "battingTeam",
        teamName(data.battingTeam)
    );

    setText(
        "liveScore",
        data.score ??
        `${data.totalRuns ?? 0}/${data.totalWickets ?? 0}`
    );

    setText(
        "liveOvers",
        data.overs ?? "0.0"
    );

    setText(
        "currentRunRate",
        decimal(
            data.currentRunRate ??
            data.runRate
        )
    );

    setText(
        "matchResult",
        data.result ||
        data.matchResult ||
        (
            data.status === "LIVE"
                ? "Match in progress"
                : ""
        )
    );

    renderInningsSummary(data.innings || []);

    renderChaseInfo(data);

    renderRecentBalls(data.recentBalls || []);

    renderInningsTabs(data);

    renderSelectedScorecard();

    renderCommentary(data);

    syncMatchCard();

    renderMatches();

    updatePredictionInfo();
}

/* ==========================================
   INNINGS SUMMARY
========================================== */

function renderInningsSummary(innings) {

    $("inningsSummary").innerHTML =
        innings.map(item => {

            const score =
                item.score ??
                `${item.totalRuns ?? 0}/${item.totalWickets ?? 0}`;

            return `
                <div class="innings-row innings-summary-item">

                    <span>
                        ${esc(teamName(item.battingTeam))}
                    </span>

                    <strong>
                        ${esc(score)}
                    </strong>

                    <span>
                        (${esc(item.overs || "0.0")} ov)
                    </span>

                </div>
            `;

        }).join("");
}

function renderChaseInfo(data) {

    const isChase = Number(data.target) > 0;

    hide("chaseInfo", !isChase);

    setText("target", data.target ?? 0);

    setText(
        "runsRequired",
        data.runsRequired ?? 0
    );

    setText(
        "ballsRemaining",
        data.ballsRemaining ?? 0
    );

    setText(
        "requiredRunRate",
        decimal(data.requiredRunRate)
    );
}

/* ==========================================
   RECENT BALLS
========================================== */

function ballDisplay(ball) {

    if (ball.display != null) {
        return String(ball.display);
    }

    if (ball.wicket) return "W";

    if (ball.extraType === "WIDE") {
        return "Wd";
    }

    if (ball.extraType === "NO_BALL") {
        return "Nb";
    }

    return String(
        Number(ball.runs || 0) +
        Number(ball.extraRuns || 0)
    );
}

function ballClass(ball) {

    if (ball.wicket) return "wicket";

    if (
        ball.extraType === "WIDE" ||
        ball.extraType === "NO_BALL"
    ) {
        return "extra";
    }

    if (Number(ball.runs) === 6) {
        return "six";
    }

    if (Number(ball.runs) === 4) {
        return "four";
    }

    return Number(ball.runs) === 0
        ? "dot"
        : "normal";
}

function renderRecentBalls(balls) {

    $("recentBalls").innerHTML =
        balls.map(ball => `
            <span
                class="ball ball-chip ${ballClass(ball)}"
                title="${esc(ball.commentary)}">

                ${esc(ballDisplay(ball))}

            </span>
        `).join("") ||
        "Waiting for deliveries...";
}

/* ==========================================
   SCORECARD INNINGS TABS
========================================== */

function renderInningsTabs(data) {

    const innings = data?.innings || [];

    const selectedExists = innings.some(item =>
        Number(item.inningsNumber) ===
        state.selectedInnings
    );

    if (!selectedExists) {

        state.selectedInnings = Number(
            data?.currentInningsNumber ||
            innings[0]?.inningsNumber ||
            0
        );
    }

    $("inningsTabs").innerHTML =
        innings.map(item => {

            const number = Number(item.inningsNumber);

            const active =
                number === state.selectedInnings;

            return `
                <button
                    class="innings-tab ${active ? "active" : ""}"
                    data-innings="${number}"
                    aria-pressed="${active}">

                    ${esc(teamName(item.battingTeam))}
                    Innings ${number}

                </button>
            `;

        }).join("");
}

/* ==========================================
   RENDER SCORECARD
========================================== */

function renderSelectedScorecard() {

    const data = state.liveScore;

    if (!data) return;

    const innings = (data.innings || []).find(item =>
        Number(item.inningsNumber) ===
        state.selectedInnings
    );

    const scorecard = innings || data;

    renderBatting(scorecard.batting || []);

    renderBowling(scorecard.bowling || []);

    setText(
        "extrasInfo",
        `Extras: ${scorecard.extras ?? 0}`
    );
}

function renderBatting(players) {

    $("battingTable").innerHTML =
        players.map(player => `
            <tr>

                <td>
                    <strong>
                        ${esc(player.playerName)}
                    </strong>

                    <small class="dismissal">
                        ${esc(
            player.dismissal ||
            (player.out ? "Out" : "Not out")
        )}
                    </small>
                </td>

                <td>${esc(player.runs ?? 0)}</td>

                <td>${esc(player.balls ?? 0)}</td>

                <td>${esc(player.fours ?? 0)}</td>

                <td>${esc(player.sixes ?? 0)}</td>

                <td>${decimal(player.strikeRate)}</td>

            </tr>
        `).join("") || `
            <tr>
                <td colspan="6">
                    No batting data yet.
                </td>
            </tr>
        `;
}

function renderBowling(players) {

    $("bowlingTable").innerHTML =
        players.map(player => `
            <tr>

                <td>
                    <strong>
                        ${esc(player.playerName)}
                    </strong>
                </td>

                <td>${esc(player.overs ?? "0.0")}</td>

                <td>${esc(player.maidens ?? 0)}</td>

                <td>${esc(player.runs ?? 0)}</td>

                <td>${esc(player.wickets ?? 0)}</td>

                <td>${decimal(player.economy)}</td>

            </tr>
        `).join("") || `
            <tr>
                <td colspan="6">
                    No bowling data yet.
                </td>
            </tr>
        `;
}

/* ==========================================
   BALL-BY-BALL COMMENTARY
========================================== */

function renderCommentary(data) {

    const balls = data.recentBalls || [];

    balls.forEach(ball => {

        const key =
            ball.ballId ??
            ball.id ??
            [
                data.currentInningsId,
                ball.overNumber,
                ball.ballNumber,
                ball.commentary
            ].join("-");

        state.commentary.set(key, ball);
    });

    const feed = Array.from(
        state.commentary.values()
    ).sort((a, b) =>
        Number(b.ballId ?? b.id ?? 0) -
        Number(a.ballId ?? a.id ?? 0)
    );

    setText(
        "latestCommentary",
        data.latestCommentary ||
        balls.at(-1)?.commentary ||
        "Waiting for first delivery..."
    );

    $("commentaryFeed").innerHTML =
        feed.map(ball => `

            <div class="commentary-item">

                <div class="commentary-over">

                    ${esc(
            ball.ballPosition ??
            `${ball.overNumber}.${ball.ballNumber}`
        )}

                </div>

                <span class="ball ball-chip ${ballClass(ball)}">

                    ${esc(ballDisplay(ball))}

                </span>

                <div class="commentary-text">

                    ${esc(
            ball.commentary ||
            `${ball.bowler || ""} to ${ball.batsman || ""}`
        )}

                </div>

            </div>

        `).join("");
}

/* ==========================================
   WEBSOCKET CONNECTION
========================================== */

function setConnectionStatus(status) {

    const element = $("connectionStatus");

    element.className =
        `connection-status ${status.toLowerCase()}`;

    element.innerHTML = `
        <span class="status-dot"></span>
        ${esc(status)}
    `;
}

function connectWebSocket() {

    if (state.stompClient?.connected) {
        return;
    }

    if (
        typeof SockJS === "undefined" ||
        typeof Stomp === "undefined"
    ) {
        setConnectionStatus("Unavailable");
        return;
    }

    clearTimeout(state.reconnectTimer);

    setConnectionStatus("Connecting");

    const socket = new SockJS("/ws/stomp");

    const client = Stomp.over(socket);

    state.stompClient = client;

    client.debug = () => {};

    client.connect(

        {},

        () => {

            if (state.stompClient !== client) {
                return;
            }

            setConnectionStatus("Connected");

            subscribeToMatch();

            refreshScore();

            refreshChat();
        },

        () => {

            if (state.stompClient !== client) {
                return;
            }

            state.subscription = null;

            state.chatSubscription = null;

            setConnectionStatus("Reconnecting");

            state.reconnectTimer = setTimeout(
                connectWebSocket,
                3000
            );
        }
    );
}

/* ==========================================
   DISCONNECT MATCH SUBSCRIPTIONS
========================================== */

function disconnectSubscription() {

    for (
        const key of [
        "subscription",
        "chatSubscription"
    ]
        ) {

        const subscription = state[key];

        state[key] = null;

        if (!subscription) continue;

        try {

            subscription.unsubscribe();

        } catch (error) {

            console.warn("Unsubscribe:", error);
        }
    }
}

/* ==========================================
   SUBSCRIBE TO LIVE SCORE AND FAN CHAT
========================================== */

function subscribeToMatch() {

    if (
        !state.stompClient?.connected ||
        state.matchId === null
    ) {
        return;
    }

    disconnectSubscription();

    const id = state.matchId;

    const version = matchVersion;

    // Live score subscription

    state.subscription =
        state.stompClient.subscribe(

            `/topic/match/${id}`,

            message => {

                if (version !== matchVersion) {
                    return;
                }

                try {

                    const data = JSON.parse(
                        message.body
                    );

                    updateLiveScore(data);

                    refreshPredictionData();

                } catch (error) {

                    console.error(
                        "WebSocket message:",
                        error
                    );
                }
            }
        );

    // Real-time fan chat subscription

    const client = state.stompClient;

    state.chatSubscription = client.subscribe(

        `/topic/match/${id}/chat`,

        message => {

            if (
                version !== matchVersion ||
                client !== state.stompClient
            ) {
                return;
            }

            try {

                const data = JSON.parse(
                    message.body
                );

                mergeChatMessages(
                    [data],
                    version
                );

            } catch (error) {

                console.error(
                    "Chat WebSocket message:",
                    error
                );
            }
        }
    );
}

/* ==========================================
   AUTHENTICATION
========================================== */

function updateAuthUI() {

    const loggedIn = Boolean(
        state.token &&
        state.user
    );

    setText(
        "loginBtn",
        loggedIn ? "Logout" : "Login"
    );

    hide("signupBtn", loggedIn);

    updatePredictionInfo();
}

function clearAuth() {

    state.token = null;

    state.user = null;

    sessionStorage.removeItem(TOKEN_KEY);

    sessionStorage.removeItem(USER_KEY);

    sessionStorage.removeItem("token");

    resetPredictionHistory();

    updateAuthUI();
}

function saveAuth(token, user) {

    state.token = token;

    state.user = user;

    sessionStorage.setItem(
        TOKEN_KEY,
        token
    );

    sessionStorage.setItem(
        USER_KEY,
        JSON.stringify(user)
    );

    sessionStorage.removeItem("token");

    resetPredictionHistory();

    updateAuthUI();
}

async function restoreSession() {

    if (!state.token) return;

    const token = state.token;

    try {

        const data = await api(
            "/auth/me",
            {},
            true
        );

        const user = data?.user || data;

        if (state.token !== token) return;

        if (
            !user?.id ||
            !["FAN", "ADMIN"].includes(user.role)
        ) {
            throw new Error("Invalid session");
        }

        saveAuth(token, user);

    } catch {

        if (state.token === token) {

            clearAuth();
        }
    }
}

function openLogin() {

    setText("loginError", "");

    if (!$("loginModal").open) {

        $("loginModal").showModal();
    }
}

function logout() {

    clearAuth();

    loadLeaderboard();

    showToast("Logged out successfully.");
}

/* ==========================================
   FAN LOGIN
========================================== */

async function handleLogin(event) {

    event.preventDefault();

    const button = event.target.querySelector(
        'button[type="submit"]'
    );

    if (button) {
        button.disabled = true;
    }

    setText("loginError", "Logging in...");

    try {

        const data = await api(

            "/auth/login",

            {
                method: "POST",

                body: JSON.stringify({

                    email:
                        $("loginEmail").value.trim(),

                    password:
                    $("loginPassword").value
                })
            }
        );

        if (
            !data?.token ||
            !data.user?.id
        ) {
            throw new Error(
                "Invalid login response"
            );
        }

        saveAuth(
            data.token,
            data.user
        );

        $("loginModal").close();

        $("loginForm").reset();

        showToast("Login successful.");

        refreshPredictionData();

    } catch (error) {

        setText(
            "loginError",
            error.message
        );

    } finally {

        if (button) {
            button.disabled = false;
        }
    }
}

/* ==========================================
   FAN SIGNUP
========================================== */

async function handleSignup(event) {

    event.preventDefault();

    const button = event.target.querySelector(
        'button[type="submit"]'
    );

    if (button) {
        button.disabled = true;
    }

    setText(
        "signupError",
        "Creating account..."
    );

    try {

        await api(

            "/auth/signup",

            {
                method: "POST",

                body: JSON.stringify({

                    name:
                        $("signupName").value.trim(),

                    email:
                        $("signupEmail").value.trim(),

                    password:
                    $("signupPassword").value
                })
            }
        );

        $("signupModal").close();

        $("signupForm").reset();

        openLogin();

        showToast(
            "Account created. Please log in."
        );

    } catch (error) {

        setText(
            "signupError",
            error.message
        );

    } finally {

        if (button) {
            button.disabled = false;
        }
    }
}

/* ==========================================
   PREDICTION MODULE
   CALCULATE AVAILABLE OVER
========================================== */

function getPredictionTarget() {

    const data = state.liveScore;

    if (
        !data ||
        data.status !== "LIVE"
    ) {
        return null;
    }

    const innings = (data.innings || []).find(item =>

        Number(item.inningsNumber) ===

        Number(data.currentInningsNumber)
    );

    if (
        !innings ||
        innings.status !== "IN_PROGRESS"
    ) {
        return null;
    }

    const legalBalls = Number(
        innings.legalBalls ??
        data.legalBalls ??
        0
    );

    if (
        !Number.isInteger(legalBalls) ||
        legalBalls < 0
    ) {
        return null;
    }

    const currentOverIndex =
        Math.floor(legalBalls / 6);

    const alreadyStarted =
        legalBalls % 6 !== 0 ||

        (data.recentBalls || []).some(ball =>

            ball.overNumber != null &&

            Number(ball.overNumber) ===
            currentOverIndex
        );

    const predictionOver =
        currentOverIndex +
        (alreadyStarted ? 2 : 1);

    const format = String(
        data.matchFormat || ""
    ).toUpperCase();

    const maxOvers = {
        T20: 20,
        ODI: 50
    }[format] ?? Infinity;

    if (predictionOver > maxOvers) {
        return null;
    }

    const wickets = Number(
        innings.totalWickets ??
        data.totalWickets ??
        0
    );

    if (wickets >= 10) {
        return null;
    }

    return {

        innings:
            Number(innings.inningsNumber),

        inningsId:
            innings.inningsId ??
            data.currentInningsId,

        over:
        predictionOver
    };
}

/* ==========================================
   PREDICTION NOTIFICATION
========================================== */

function predictionMessage(
    message = "",
    type = ""
) {
    setText(
        "predictionMessage",
        message
    );

    const element = $("predictionMessage");

    element.classList.remove(
        "success",
        "error",
        "warning"
    );

    if (type) {

        element.classList.add(type);
    }
}

/* ==========================================
   RESET PREDICTION HISTORY
========================================== */

function resetPredictionHistory() {

    ++historyVersion;

    state.predictions = [];

    state.historyReady = false;

    state.historyError = "";

    state.targetKey = "";

    state.selectedBucket = null;

    predictionMessage();

    renderPredictionHistory();
}

/* ==========================================
   CHECK EXISTING PREDICTION
========================================== */

function existingPrediction(target) {

    return state.predictions.find(item =>

        Number(item.inningsNumber) ===
        target.innings

        &&

        Number(item.overNumber) ===
        target.over
    );
}

/* ==========================================
   UPDATE PREDICTION SECTION
========================================== */

function updatePredictionInfo() {

    const target = getPredictionTarget();

    const key = target

        ? [
            state.matchId,
            target.inningsId,
            target.innings,
            target.over
        ].join(":")

        : "";

    if (key !== state.targetKey) {

        state.targetKey = key;

        state.selectedBucket = null;

        predictionMessage();
    }

    const loggedIn = Boolean(
        state.token &&
        state.user
    );

    const existing = target
        ? existingPrediction(target)
        : null;

    const canPredict = Boolean(

        target &&
        loggedIn &&
        state.historyReady &&
        !state.historyError &&
        !existing &&
        !state.submitting
    );

    let status = "closed";

    let label = "Closed";

    let info =
        "Predictions are available during live matches.";

    if (!state.liveScore) {

        status = "waiting";

        label = "Waiting";

        info = "Loading match details...";

    } else if (

        state.liveScore.status === "LIVE" &&
        !target

    ) {

        status = "waiting";

        label = "Waiting";

        info =
            "No available over. Waiting for the next innings or match result.";

    } else if (target) {

        if (!loggedIn) {

            status = "open";

            label = "Open";

            info =
                `Log in to predict runs for over ${target.over}.`;

        } else if (existing) {

            status =
                existing.status === "PENDING"
                    ? "pending"
                    : "submitted";

            label =
                existing.status === "PENDING"
                    ? "Pending"
                    : "Submitted";

            info =
                `Your prediction: ${existing.bucket} for over ${target.over}.`;

        } else if (

            !state.historyReady ||
            state.historyError ||
            state.submitting

        ) {

            status = "waiting";

            label = "Waiting";

            info =
                state.historyError ||
                (
                    state.submitting
                        ? "Submitting prediction..."
                        : "Checking your predictions..."
                );

        } else {

            status = "open";

            label = "Open";

            info =
                `Predict runs for over ${target.over}.`;
        }
    }

    $("predictionStatus").className =
        `prediction-status ${status}`;

    setText(
        "predictionStatus",
        label
    );

    setText(
        "predictionInfo",
        info
    );

    hide(
        "predictionTarget",
        !target
    );

    setText(
        "predictionInnings",
        target?.innings ?? "--"
    );

    setText(
        "predictionOver",
        target?.over ?? "--"
    );

    hide(
        "predictionLoginNotice",
        loggedIn
    );

    hide(
        "predictionHistoryContent",
        !loggedIn
    );

    document.querySelectorAll(
        ".prediction-btn"
    ).forEach(button => {

        const selected =
            button.dataset.bucket ===
            state.selectedBucket;

        button.disabled = !canPredict;

        button.classList.toggle(
            "active",
            selected
        );

        button.classList.toggle(
            "selected",
            selected
        );

        button.setAttribute(
            "aria-pressed",
            String(selected)
        );
    });

    $("submitPrediction").disabled =
        !(canPredict && state.selectedBucket);
}

/* ==========================================
   LOAD PERSONAL PREDICTION HISTORY
========================================== */

async function loadPredictionHistory() {

    if (
        !state.token ||
        !state.user ||
        state.matchId === null
    ) {
        return;
    }

    const version = ++historyVersion;

    const match = matchVersion;

    const token = state.token;

    const id = state.matchId;

    try {

        const data = await api(
            `/matches/${id}/predictions/me`,
            {},
            true
        );

        if (
            version !== historyVersion ||
            match !== matchVersion ||
            token !== state.token
        ) {
            return;
        }

        if (!Array.isArray(data)) {
            throw new Error(
                "Invalid prediction history"
            );
        }

        state.predictions = data;

        state.historyReady = true;

        state.historyError = "";

    } catch (error) {

        if (
            version !== historyVersion ||
            match !== matchVersion ||
            token !== state.token
        ) {
            return;
        }

        state.historyReady = false;

        state.historyError = error.message;
    }

    renderPredictionHistory();

    updatePredictionInfo();
}

/* ==========================================
   RENDER PREDICTION HISTORY
   POINTS AND ACCURACY
========================================== */

function renderPredictionHistory() {

    const all = state.predictions;

    const evaluated = all.filter(item =>

        item.status === "EVALUATED"
    );

    const correct = evaluated.filter(item =>

        item.bucket === item.actualBucket
    ).length;

    const points = evaluated.reduce(

        (sum, item) =>
            sum + Number(item.points || 0),

        0
    );

    const accuracy = evaluated.length

        ? Math.round(
        correct * 100 / evaluated.length
    ) + "%"

        : "0%";

    setText(
        "myPredictionPoints",
        points
    );

    setText(
        "myTotalPredictions",
        all.length
    );

    setText(
        "myCorrectPredictions",
        correct
    );

    setText(
        "myPredictionAccuracy",
        accuracy
    );

    const history = $("myPredictionHistory");

    if (!history) return;

    if (state.historyError) {

        history.textContent =
            state.historyError;

        return;
    }

    if (
        !state.historyReady &&
        !all.length
    ) {

        history.textContent =
            state.user
                ? "Loading your predictions..."
                : "Log in to view your predictions.";

        return;
    }

    if (!all.length) {

        history.textContent =
            "No predictions yet.";

        return;
    }

    const sorted = [...all].sort(

        (a, b) => Number(b.id) - Number(a.id)
    );

    history.innerHTML = sorted.map(item => {

        const cancelled =
            item.status === "CANCELLED";

        const pending =
            item.status === "PENDING";

        let type;

        if (cancelled) {

            type = "cancelled";

        } else if (pending) {

            type = "pending";

        } else if (
            item.bucket === item.actualBucket
        ) {

            type = "correct";

        } else if (Number(item.points) > 0) {

            type = "adjacent";

        } else {

            type = "incorrect";
        }

        const labels = {
            cancelled: "Cancelled",
            pending: "Pending",
            correct: "Correct",
            adjacent: "Close prediction",
            incorrect: "Incorrect"
        };

        const label = labels[type];

        const points = Number(
            item.points || 0
        );

        const actual = item.actualRuns == null

            ? "--"

            : `${item.actualRuns} runs (${item.actualBucket})`;

        return `

            <div class="prediction-history-item ${type}">

                <div class="prediction-history-top">

                    <strong class="prediction-history-title">

                        Innings ${esc(item.inningsNumber)}
                        · Over ${esc(item.overNumber)}

                    </strong>

                    <span class="prediction-history-points
                        ${points === 0 ? "zero" : ""}">

                        +${points} pts

                    </span>

                </div>

                <div class="prediction-history-details">

                    <div class="prediction-history-row">

                        Your prediction:

                        <strong>
                            ${esc(item.bucket)}
                        </strong>

                    </div>

                    <div class="prediction-history-row">

                        Actual:

                        <strong>
                            ${esc(actual)}
                        </strong>

                    </div>

                </div>

                <span class="prediction-result-badge ${type}">
                    ${label}
                </span>

                <div class="prediction-history-time">

                    ${esc(
            formatDate(
                item.evaluatedAt ||
                item.createdAt
            )
        )}

                </div>

            </div>

        `;

    }).join("");
}

/* ==========================================
   SUBMIT OVER PREDICTION
========================================== */

async function submitPrediction() {

    if (
        !state.token ||
        !state.user
    ) {

        openLogin();

        return;
    }

    const target = getPredictionTarget();

    const bucket = state.selectedBucket;

    if (
        !target ||
        !["LOW", "MEDIUM", "HIGH"].includes(bucket) ||
        state.submitting ||
        !state.historyReady ||
        state.historyError ||
        existingPrediction(target)
    ) {
        return;
    }

    const id = state.matchId;

    const version = matchVersion;

    const token = state.token;

    state.submitting = true;

    updatePredictionInfo();

    predictionMessage("Submitting...");

    try {

        const saved = await api(

            `/matches/${id}/predictions`,

            {
                method: "POST",

                body: JSON.stringify({

                    innings: target.innings,

                    over: target.over,

                    bucket: bucket
                })
            },

            true
        );

        if (
            version !== matchVersion ||
            token !== state.token
        ) {
            return;
        }

        ++historyVersion;

        if (saved?.id != null) {

            state.predictions = [

                saved,

                ...state.predictions.filter(item =>

                    item.id !== saved.id
                )
            ];
        }

        state.selectedBucket = null;

        state.historyReady = false;

        renderPredictionHistory();

        updatePredictionInfo();

        predictionMessage(
            "Prediction submitted successfully.",
            "success"
        );

    } catch (error) {

        if (
            version === matchVersion &&
            token === state.token
        ) {

            state.historyReady = false;

            predictionMessage(
                error.message,
                "error"
            );
        }

    } finally {

        state.submitting = false;

        updatePredictionInfo();

        refreshPredictionData();
    }
}

/* ==========================================
   LEADERBOARD
========================================== */

async function loadLeaderboard() {

    if (state.matchId === null) {
        return;
    }

    const version = ++leaderboardVersion;

    const match = matchVersion;

    try {

        const data = await api(

            `/matches/${state.matchId}/leaderboard`
        );

        if (
            version !== leaderboardVersion ||
            match !== matchVersion
        ) {
            return;
        }

        const players = Array.isArray(data)

            ? data

            : data?.leaderboard || [];

        $("leaderboardTable").innerHTML =

            players.map((player, index) => {

                const you =
                    state.user &&
                    Number(player.userId) ===
                    Number(state.user.id);

                return `

                    <tr class="${you ? "current-user-row" : ""}">

                        <td>
                            ${esc(player.rank ?? index + 1)}
                        </td>

                        <td>

                            ${esc(player.name || "Fan")}

                            ${you ? `
                                <span class="leaderboard-you">
                                    You
                                </span>
                            ` : ""}

                        </td>

                        <td>
                            ${esc(player.points ?? 0)}
                        </td>

                    </tr>

                `;

            }).join("") || `

                <tr>
                    <td colspan="3">
                        No predictions yet.
                    </td>
                </tr>

            `;

    } catch {

        if (
            version === leaderboardVersion &&
            match === matchVersion
        ) {

            $("leaderboardTable").innerHTML = `

                <tr>
                    <td colspan="3">
                        Leaderboard currently unavailable.
                    </td>
                </tr>

            `;
        }
    }
}

/* ==========================================
   AUTOMATIC PREDICTION REFRESH
========================================== */

function refreshPredictionData() {

    loadLeaderboard();

    if (
        state.token &&
        state.user
    ) {

        loadPredictionHistory();
    }
}

/* ==========================================
   AI - ASK THE MATCH
========================================== */

async function askMatch(question) {

    question = question.trim();

    if (
        !question ||
        state.matchId === null
    ) {
        return;
    }

    const version = ++askVersion;

    const match = matchVersion;

    setText(
        "aiAnswer",
        "Analysing match statistics..."
    );

    try {

        const data = await api(

            `/matches/${state.matchId}/ask`,

            {
                method: "POST",

                body: JSON.stringify({

                    question: question
                })
            }
        );

        if (
            version === askVersion &&
            match === matchVersion
        ) {

            setText(
                "aiAnswer",
                data?.answer ||
                "No answer is available."
            );
        }

    } catch (error) {

        if (
            version === askVersion &&
            match === matchVersion
        ) {

            setText(
                "aiAnswer",
                error.message
            );
        }
    }
}

/* ==========================================
   REAL-TIME FAN CHAT
========================================== */

/* ------------------------------------------
   UPDATE CHAT FORM
------------------------------------------ */

function updateChatForm() {

    const input = $("chatInput");

    const button = $("chatForm")?.querySelector(
        'button[type="submit"]'
    );

    if (input) {

        input.maxLength = CHAT_MESSAGE_LIMIT;
    }

    if (button) {

        button.disabled = Boolean(
            state.chatPosting
        );
    }
}

/* ------------------------------------------
   RESET CHAT WHEN SWITCHING MATCH
------------------------------------------ */

function resetChat() {

    state.chatMessages.clear();

    state.chatRequest = null;

    state.chatPosting = null;

    state.chatReady = false;

    state.chatLoadError = "";

    setText("chatError", "");

    updateChatForm();
}

/* ------------------------------------------
   RENDER FAN CHAT MESSAGES
------------------------------------------ */

function renderChat() {

    const container = $("chatMessages");

    if (!container) return;

    const messages = Array.from(
        state.chatMessages.values()
    ).sort((a, b) => a.id - b.id);

    if (!messages.length) {

        container.textContent =

            state.chatLoadError

                ? "Unable to load chat. Retrying shortly..."

                : state.chatReady

                    ? "No messages yet. Start the conversation!"

                    : "Loading chat messages...";

        return;
    }

    // Preserve scroll position when reading old messages.

    const nearBottom =

        container.scrollHeight -
        container.scrollTop -
        container.clientHeight < 80;

    const previousTop = container.scrollTop;

    const fragment =
        document.createDocumentFragment();

    for (const message of messages) {

        const row = document.createElement("div");

        row.className = "chat-message";

        row.dataset.messageId =
            String(message.id);

        // Message header

        const meta = document.createElement("div");

        meta.className = "chat-meta";

        // Username

        const name = document.createElement("strong");

        name.className = "chat-user";

        name.textContent =
            message.userName || "Fan";

        meta.appendChild(name);

        // Admin badge

        if (message.role === "ADMIN") {

            const badge =
                document.createElement("span");

            badge.className = "chat-role";

            badge.textContent = " • Admin";

            meta.appendChild(badge);
        }

        // Message timestamp

        if (message.createdAt) {

            const time =
                document.createElement("small");

            time.className = "chat-time";

            time.textContent =

                " · " + formatDate(message.createdAt);

            meta.appendChild(time);
        }

        // Message content

        const body = document.createElement("div");

        body.className = "chat-text";

        // Prevent HTML and JavaScript injection.

        body.textContent = message.text;

        body.style.whiteSpace = "pre-wrap";

        body.style.overflowWrap = "anywhere";

        row.appendChild(meta);

        row.appendChild(body);

        fragment.appendChild(row);
    }

    container.replaceChildren(fragment);

    // Scroll to latest message unless user is reading history.

    if (nearBottom) {

        container.scrollTop =
            container.scrollHeight;

    } else {

        container.scrollTop = previousTop;
    }
}

/* ------------------------------------------
   MERGE MESSAGES AND PREVENT DUPLICATES
------------------------------------------ */

function mergeChatMessages(

    messages,

    version = matchVersion

) {

    if (
        version !== matchVersion ||
        state.matchId === null ||
        !Array.isArray(messages)
    ) {
        return;
    }

    let changed = false;

    for (const message of messages) {

        if (

            !message ||

            !Number.isSafeInteger(
                Number(message.id)
            ) ||

            Number(message.id) <= 0 ||

            Number(message.matchId) !==
            state.matchId ||

            typeof message.text !== "string"

        ) {
            continue;
        }

        const id = Number(message.id);

        // Database message ID prevents duplicate messages.

        if (!state.chatMessages.has(id)) {

            state.chatMessages.set(
                id,
                {
                    ...message,
                    id
                }
            );

            changed = true;
        }
    }

    // Keep the latest 50 messages only.

    if (
        state.chatMessages.size >
        CHAT_HISTORY_LIMIT
    ) {

        const ids = Array.from(
            state.chatMessages.keys()
        ).sort((a, b) => a - b);

        for (
            const id of
            ids.slice(0, -CHAT_HISTORY_LIMIT)
            ) {

            state.chatMessages.delete(id);
        }
    }

    if (changed) {

        renderChat();
    }
}

/* ------------------------------------------
   LOAD CHAT HISTORY FROM DATABASE
------------------------------------------ */

async function refreshChat() {

    if (
        state.matchId === null ||
        state.chatRequest
    ) {
        return;
    }

    const request = {

        id: state.matchId,

        version: matchVersion
    };

    state.chatRequest = request;

    try {

        const data = await api(

            `/matches/${request.id}/chat`
        );

        // Ignore previous match responses.

        if (request.version !== matchVersion) {
            return;
        }

        if (!Array.isArray(data)) {

            throw new Error(
                "Invalid chat history response"
            );
        }

        const needsStatusRender =

            !state.chatReady ||

            Boolean(state.chatLoadError);

        state.chatReady = true;

        state.chatLoadError = "";

        // Merge stored messages with received WebSocket messages.

        mergeChatMessages(
            data,
            request.version
        );

        if (
            needsStatusRender &&
            !state.chatMessages.size
        ) {

            renderChat();
        }

    } catch (error) {

        if (request.version !== matchVersion) {
            return;
        }

        state.chatLoadError = error.message;

        if (!state.chatMessages.size) {

            renderChat();
        }

    } finally {

        if (state.chatRequest === request) {

            state.chatRequest = null;
        }
    }
}

/* ------------------------------------------
   SEND FAN CHAT MESSAGE
------------------------------------------ */

async function sendChat(event) {

    event.preventDefault();

    // Only logged-in fans and admins can send messages.

    if (
        !state.token ||
        !state.user
    ) {

        openLogin();

        return;
    }

    if (
        state.matchId === null ||
        state.chatPosting
    ) {
        return;
    }

    const input = $("chatInput");

    const originalValue = input.value;

    const text = originalValue.trim();

    // Validate message.

    if (!text) {

        setText(
            "chatError",
            "Please enter a message."
        );

        return;
    }

    if (text.length > CHAT_MESSAGE_LIMIT) {

        setText(
            "chatError",
            "Message must not exceed 500 characters."
        );

        return;
    }

    const request = {

        id: state.matchId,

        version: matchVersion
    };

    state.chatPosting = request;

    updateChatForm();

    setText("chatError", "");

    try {

        const message = await api(

            `/matches/${request.id}/chat`,

            {

                method: "POST",

                body: JSON.stringify({

                    text: text
                })
            },

            true
        );

        if (request.version !== matchVersion) {
            return;
        }

        // Add the message immediately.
        // Duplicate WebSocket messages will be ignored.

        if (
            message &&
            message.id != null
        ) {

            mergeChatMessages(
                [message],
                request.version
            );

        } else {

            refreshChat();
        }

        // Do not clear new text typed during submission.

        if (input.value === originalValue) {

            input.value = "";
        }

        showToast("Message sent.");

    } catch (error) {

        if (request.version === matchVersion) {

            setText(
                "chatError",
                error.message
            );
        }

    } finally {

        if (state.chatPosting === request) {

            state.chatPosting = null;

            updateChatForm();
        }
    }
}

/* ==========================================
   EVENT LISTENERS
========================================== */

function setupEvents() {

    /* --------------------------------------
       MATCH FILTERS
    -------------------------------------- */

    document.querySelectorAll(
        ".filter-btn"
    ).forEach(button => {

        button.addEventListener("click", () => {

            document.querySelectorAll(
                ".filter-btn"
            ).forEach(item => {

                item.classList.toggle(
                    "active",
                    item === button
                );

                item.setAttribute(
                    "aria-pressed",
                    String(item === button)
                );
            });

            state.filter =
                button.dataset.status;

            renderMatches();
        });
    });

    /* --------------------------------------
       REFRESH MATCHES
    -------------------------------------- */

    $("refreshMatches").addEventListener(

        "click",

        () => {

            loadMatches();

            refreshScore();

            refreshChat();
        }
    );

    /* --------------------------------------
       OPEN MATCH
    -------------------------------------- */

    $("matchList").addEventListener(

        "click",

        event => {

            const button = event.target.closest(

                "[data-match-id]"
            );

            if (button) {

                openMatch(
                    Number(button.dataset.matchId)
                );
            }
        }
    );

    /* --------------------------------------
       SELECT INNINGS
    -------------------------------------- */

    $("inningsTabs").addEventListener(

        "click",

        event => {

            const button = event.target.closest(

                "[data-innings]"
            );

            if (
                !button ||
                !state.liveScore
            ) {
                return;
            }

            state.selectedInnings =

                Number(button.dataset.innings);

            renderInningsTabs(
                state.liveScore
            );

            renderSelectedScorecard();
        }
    );

    /* --------------------------------------
       LOGIN AND LOGOUT
    -------------------------------------- */

    $("loginBtn").addEventListener(

        "click",

        () => {

            if (state.user) {

                logout();

            } else {

                openLogin();
            }
        }
    );

    /* --------------------------------------
       SIGNUP MODAL
    -------------------------------------- */

    $("signupBtn").addEventListener(

        "click",

        () => {

            setText(
                "signupError",
                ""
            );

            $("signupModal").showModal();
        }
    );

    /* --------------------------------------
       PREDICTION LOGIN BUTTON
    -------------------------------------- */

    $("predictionLoginBtn")?.addEventListener(

        "click",

        openLogin
    );

    /* --------------------------------------
       CLOSE MODALS
    -------------------------------------- */

    document.querySelectorAll(

        "[data-close]"

    ).forEach(button => {

        button.addEventListener("click", () => {

            $(button.dataset.close)?.close();
        });
    });

    /* --------------------------------------
       AUTHENTICATION FORMS
    -------------------------------------- */

    $("loginForm").addEventListener(

        "submit",

        handleLogin
    );

    $("signupForm").addEventListener(

        "submit",

        handleSignup
    );

    /* --------------------------------------
       PREDICTION CATEGORY BUTTONS
    -------------------------------------- */

    document.querySelectorAll(

        ".prediction-btn"

    ).forEach(button => {

        button.addEventListener("click", () => {

            if (button.disabled) {

                return;
            }

            state.selectedBucket =

                button.dataset.bucket;

            predictionMessage();

            updatePredictionInfo();
        });
    });

    /* --------------------------------------
       SUBMIT PREDICTION
    -------------------------------------- */

    $("submitPrediction").addEventListener(

        "click",

        submitPrediction
    );

    /* --------------------------------------
       ASK THE MATCH FORM
    -------------------------------------- */

    $("askForm").addEventListener(

        "submit",

        event => {

            event.preventDefault();

            askMatch(
                $("questionInput").value
            );
        }
    );

    /* --------------------------------------
       SUGGESTED QUESTIONS
    -------------------------------------- */

    document.querySelectorAll(

        ".question-chip"

    ).forEach(button => {

        button.addEventListener("click", () => {

            const question =

                button.dataset.question;

            $("questionInput").value = question;

            askMatch(question);
        });
    });

    /* --------------------------------------
       FAN CHAT FORM
    -------------------------------------- */

    updateChatForm();

    $("chatForm").addEventListener(

        "submit",

        sendChat
    );

    /* --------------------------------------
       NAVIGATION
    -------------------------------------- */

    document.querySelectorAll(

        ".nav-link"

    ).forEach(link => {

        link.addEventListener("click", () => {

            document.querySelectorAll(

                ".nav-link"

            ).forEach(item => {

                item.classList.toggle(

                    "active",

                    item === link
                );
            });
        });
    });
}

/* ==========================================
   INITIALIZE KRIKBUZZ LIVE
========================================== */

async function initialize() {

    setupEvents();

    updateAuthUI();

    await restoreSession();

    connectWebSocket();

    await loadMatches();

    const first =

        state.matches.find(match =>

            match.status === "LIVE"

        ) ||

        state.matches[0];

    if (
        first &&
        state.matchId === null
    ) {

        await openMatch(

            first.id,

            false
        );
    }

    /*
     * REST fallback refresh every 8 seconds.
     *
     * Updates live score, prediction history,
     * leaderboard and fan chat.
     */

    setInterval(

        () => {

            refreshScore();

            refreshChat();
        },

        8000
    );

    console.log(

        "Krikbuzz Live initialized."
    );
}

document.addEventListener(

    "DOMContentLoaded",

    initialize
);