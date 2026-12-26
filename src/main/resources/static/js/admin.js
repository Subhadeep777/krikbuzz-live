// ==========================================
// KRIKBUZZ LIVE - ADMIN DASHBOARD
// ==========================================

const API_BASE = "/api";
const TOKEN_KEY = "krikbuzz_token";
const USER_KEY = "krikbuzz_user";

let currentUser = null;
let notificationTimer = null;

let registeredMatches = [];
let inningsLiveMatches = [];
let registeredInnings = [];

let inningsRequestVersion = 0;
let inningsBusy = false;

let scoringMatches = [];
let scoringInningsList = [];
let activeScoringInnings = null;

let scoringBusy = false;
let scoringLoading = false;
let scoringRequestVersion = 0;

// ==========================================
// INITIALIZATION
// ==========================================

document.addEventListener("DOMContentLoaded", initializeAdmin);

function el(id) {
    return document.getElementById(id);
}

async function initializeAdmin() {

    const authenticated = await verifyAdmin();

    if (!authenticated) return;

    el("adminLayout").hidden = false;

    el("adminName").textContent =
        currentUser.name || "Administrator";

    setupNavigation();
    setupEventListeners();
    setupScoringListeners();

    await loadDashboard();
}

// ==========================================
// AUTHENTICATION
// ==========================================

function getToken() {
    return sessionStorage.getItem(TOKEN_KEY);
}

async function verifyAdmin() {

    const token = getToken();

    if (!token) {
        logout();
        return false;
    }

    try {

        const response = await fetch(`${API_BASE}/auth/me`, {
            headers: {
                Authorization: `Bearer ${token}`
            }
        });

        if (!response.ok) {
            throw new Error("Unable to verify administrator");
        }

        const data = await response.json();

        currentUser = data.user || data;

        if (currentUser.role !== "ADMIN") {
            logout();
            return false;
        }

        return true;

    } catch (error) {

        console.error(error);
        logout();
        return false;
    }
}

function logout() {

    sessionStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(USER_KEY);

    window.location.replace("/login.html");
}

// ==========================================
// API REQUEST
// ==========================================

async function apiRequest(endpoint, options = {}) {

    const headers = new Headers(options.headers || {});

    const token = getToken();

    if (token) {
        headers.set("Authorization", `Bearer ${token}`);
    }

    if (options.body && !headers.has("Content-Type")) {
        headers.set("Content-Type", "application/json");
    }

    const response = await fetch(`${API_BASE}${endpoint}`, {
        ...options,
        headers
    });

    if (response.status === 401) {
        logout();
        throw new Error("Session expired");
    }

    if (response.status === 403) {
        throw new Error("Access denied");
    }

    if (response.status === 204) {
        return null;
    }

    const contentType =
        response.headers.get("content-type") || "";

    const data = contentType.includes("json")
        ? await response.json()
        : await response.text();

    if (!response.ok) {

        throw new Error(
            data?.message ||
            data?.detail ||
            `Request failed: ${response.status}`
        );
    }

    return data;
}

// ==========================================
// NAVIGATION
// ==========================================

function setupNavigation() {

    document.querySelectorAll(".nav-link")
        .forEach(link => {

            link.addEventListener("click", () => {
                showSection(link.dataset.section);
            });
        });
}

function showSection(sectionId) {

    const target = el(sectionId);

    if (!target) return;

    document.querySelectorAll(".page-section")
        .forEach(section => {

            section.classList.remove("active");
            section.hidden = true;
        });

    document.querySelectorAll(".nav-link")
        .forEach(link => {

            link.classList.toggle(
                "active",
                link.dataset.section === sectionId
            );
        });

    target.hidden = false;
    target.classList.add("active");

    const titles = {
        dashboard: "Admin Dashboard",
        teams: "Team Management",
        players: "Player Management",
        matches: "Match Management",
        innings: "Innings Management",
        scoring: "Live Scoring"
    };

    el("pageTitle").textContent =
        titles[sectionId] || "Admin Dashboard";

    switch (sectionId) {

        case "dashboard":
            loadDashboard();
            break;

        case "teams":
            loadTeams();
            break;

        case "players":
            loadPlayerManagement();
            break;

        case "matches":
            closeTossPanel();
            loadMatchManagement();
            break;

        case "innings":
            loadInningsManagement();
            break;

        case "scoring":
            loadScoringManagement();
            break;
    }
}

// ==========================================
// EVENT LISTENERS
// ==========================================

function setupEventListeners() {

    el("logoutBtn").addEventListener("click", () => {

        if (confirm("Are you sure you want to logout?")) {
            logout();
        }
    });

    el("refreshDashboard")
        .addEventListener("click", loadDashboard);

    el("teamForm")
        .addEventListener("submit", createTeam);

    el("playerForm")
        .addEventListener("submit", createPlayer);

    el("matchForm")
        .addEventListener("submit", createMatch);

    el("refreshMatches")
        .addEventListener("click", loadMatchManagement);

    el("tossForm")
        .addEventListener("submit", recordToss);

    el("cancelToss")
        .addEventListener("click", closeTossPanel);

    el("matchTeam1")
        .addEventListener("change", updateTeamOptions);

    el("matchTeam2")
        .addEventListener("change", updateTeamOptions);

    el("inningsMatch")
        .addEventListener("change", handleInningsMatchChange);

    el("inningsForm")
        .addEventListener("submit", createInnings);

    el("refreshInnings")
        .addEventListener("click", loadInningsManagement);
}

// ==========================================
// DASHBOARD
// ==========================================

async function loadDashboard() {

    try {

        const [teams, players, matches] =
            await Promise.all([
                apiRequest("/teams"),
                apiRequest("/players"),

                // Numeric match IDs for admin compatibility
                apiRequest("/matches?numericOnly=true")
            ]);

        el("totalTeams").textContent = teams.length;
        el("totalPlayers").textContent = players.length;
        el("totalMatches").textContent = matches.length;

        el("liveMatches").textContent =
            matches.filter(
                match => match.status === "LIVE"
            ).length;

        renderRecentMatches(matches);

    } catch (error) {

        showNotification(error.message, "error");
    }
}

function renderRecentMatches(matches) {

    const tbody = el("recentMatchesBody");

    tbody.replaceChildren();

    if (!matches.length) {

        renderEmptyRow(tbody, 5, "No matches available");
        return;
    }

    [...matches]
        .sort((a, b) => b.id - a.id)
        .slice(0, 10)
        .forEach(match => {

            const row = document.createElement("tr");

            appendCell(row, match.id);
            appendCell(row, getMatchName(match));
            appendCell(row, match.matchFormat);
            appendCell(row, match.venue);
            appendStatusCell(row, match.status);

            tbody.appendChild(row);
        });
}

// ==========================================
// TEAM MANAGEMENT
// ==========================================

async function createTeam(event) {

    event.preventDefault();

    const form = event.currentTarget;

    if (form.dataset.submitting === "true") return;

    const team = {
        name: el("teamName").value.trim(),

        shortName: el("teamShortName")
            .value.trim().toUpperCase(),

        country: el("teamCountry").value.trim()
    };

    if (!team.name || !team.shortName || !team.country) {

        showNotification(
            "Please fill in all team fields",
            "error"
        );

        return;
    }

    const button = form.querySelector('button[type="submit"]');

    form.dataset.submitting = "true";

    button.disabled = true;
    button.textContent = "Adding Team...";

    try {

        await apiRequest("/teams", {
            method: "POST",
            body: JSON.stringify(team)
        });

        form.reset();

        showNotification("Team added successfully!");

        await Promise.all([
            loadTeams(),
            loadDashboard()
        ]);

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        delete form.dataset.submitting;

        button.disabled = false;
        button.textContent = "Add Team";
    }
}

async function loadTeams() {

    const tbody = el("teamsTableBody");

    tbody.replaceChildren();

    renderEmptyRow(tbody, 5, "Loading teams...");

    try {

        const teams = await apiRequest("/teams");

        tbody.replaceChildren();

        if (!teams.length) {

            renderEmptyRow(tbody, 5, "No teams available");
            return;
        }

        teams.forEach(team => {

            const row = document.createElement("tr");

            appendCell(row, team.id);
            appendCell(row, team.name);
            appendCell(row, team.shortName);
            appendCell(row, team.country);
            appendCell(row, "Coming soon");

            tbody.appendChild(row);
        });

    } catch (error) {

        tbody.replaceChildren();

        renderEmptyRow(tbody, 5, "Unable to load teams");

        showNotification(error.message, "error");
    }
}

// ==========================================
// PLAYER MANAGEMENT
// ==========================================

async function loadPlayerManagement() {

    await Promise.all([
        loadPlayerTeams(),
        loadPlayers()
    ]);
}

async function loadPlayerTeams() {

    const select = el("playerTeam");

    const selected = select.value;

    select.disabled = true;

    try {

        const teams = await apiRequest("/teams");

        populateTeamDropdown(
            select,
            teams,
            "Select Team",
            selected
        );

    } catch (error) {

        showNotification(error.message, "error");
    }
}

async function createPlayer(event) {

    event.preventDefault();

    const form = event.currentTarget;

    if (form.dataset.submitting === "true") return;

    const button = form.querySelector('button[type="submit"]');

    const teamId = Number(el("playerTeam").value);

    const player = {
        name: el("playerName").value.trim(),
        role: el("playerRole").value,
        battingStyle: el("playerBattingStyle").value,

        bowlingStyle:
            el("playerBowlingStyle").value || "NONE",

        team: {
            id: teamId
        }
    };

    if (
        !player.name ||
        !player.role ||
        !player.battingStyle ||
        !Number.isSafeInteger(teamId) ||
        teamId <= 0
    ) {

        showNotification(
            "Please fill in all player fields",
            "error"
        );

        return;
    }

    form.dataset.submitting = "true";

    button.disabled = true;
    button.textContent = "Adding Player...";

    try {

        await apiRequest("/players", {
            method: "POST",
            body: JSON.stringify(player)
        });

        form.reset();

        showNotification("Player added successfully!");

        await Promise.all([
            loadPlayers(),
            loadDashboard()
        ]);

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        delete form.dataset.submitting;

        button.disabled = false;
        button.textContent = "Add Player";
    }
}

async function loadPlayers() {

    const tbody = el("playersTableBody");

    tbody.replaceChildren();

    renderEmptyRow(tbody, 6, "Loading players...");

    try {

        const players = await apiRequest("/players");

        tbody.replaceChildren();

        if (!players.length) {

            renderEmptyRow(tbody, 6, "No players available");
            return;
        }

        players.forEach(player => {

            const row = document.createElement("tr");

            appendCell(row, player.id);
            appendCell(row, player.name);
            appendCell(row, player.team?.name);
            appendCell(row, player.role);
            appendCell(row, player.battingStyle);
            appendCell(row, player.bowlingStyle || "None");

            tbody.appendChild(row);
        });

    } catch (error) {

        tbody.replaceChildren();

        renderEmptyRow(tbody, 6, "Unable to load players");

        showNotification(error.message, "error");
    }
}

// ==========================================
// MATCH MANAGEMENT
// ==========================================

async function loadMatchManagement() {

    await Promise.all([
        loadMatchTeams(),
        loadMatches()
    ]);
}

async function loadMatchTeams() {

    const team1 = el("matchTeam1");
    const team2 = el("matchTeam2");

    const selected1 = team1.value;
    const selected2 = team2.value;

    team1.disabled = true;
    team2.disabled = true;

    try {

        const teams = await apiRequest("/teams");

        populateTeamDropdown(
            team1,
            teams,
            "Select Team 1",
            selected1
        );

        populateTeamDropdown(
            team2,
            teams,
            "Select Team 2",
            selected2
        );

        updateTeamOptions();

    } catch (error) {

        showNotification(error.message, "error");
    }
}

function updateTeamOptions() {

    const team1 = el("matchTeam1");
    const team2 = el("matchTeam2");

    if (team1.value && team1.value === team2.value) {
        team2.value = "";
    }

    Array.from(team1.options).forEach(option => {

        option.disabled =
            option.value !== "" &&
            option.value === team2.value;
    });

    Array.from(team2.options).forEach(option => {

        option.disabled =
            option.value !== "" &&
            option.value === team1.value;
    });
}

async function createMatch(event) {

    event.preventDefault();

    const form = event.currentTarget;

    if (form.dataset.submitting === "true") return;

    const button = form.querySelector('button[type="submit"]');

    const team1Id = Number(el("matchTeam1").value);
    const team2Id = Number(el("matchTeam2").value);

    const format = el("matchFormat").value;
    const venue = el("matchVenue").value.trim();
    const date = el("matchDate").value;

    if (
        !Number.isSafeInteger(team1Id) ||
        !Number.isSafeInteger(team2Id) ||
        team1Id <= 0 ||
        team2Id <= 0 ||
        !venue ||
        !date ||
        !["T20", "ODI", "TEST"].includes(format)
    ) {

        showNotification(
            "Please fill in all match fields",
            "error"
        );

        return;
    }

    if (team1Id === team2Id) {

        showNotification(
            "Both teams cannot be the same",
            "error"
        );

        return;
    }

    const match = {

        team1: {
            id: team1Id
        },

        team2: {
            id: team2Id
        },

        matchFormat: format,
        venue: venue,

        matchDate: date.length === 16
            ? date + ":00"
            : date,

        status: "UPCOMING"
    };

    form.dataset.submitting = "true";

    button.disabled = true;
    button.textContent = "Creating Match...";

    try {

        // POST endpoint remains unchanged

        await apiRequest("/matches", {
            method: "POST",
            body: JSON.stringify(match)
        });

        form.reset();

        updateTeamOptions();

        showNotification("Match created successfully!");

        await Promise.all([
            loadMatches(),
            loadDashboard()
        ]);

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        delete form.dataset.submitting;

        button.disabled = false;
        button.textContent = "Create Match";
    }
}

async function loadMatches() {

    const tbody = el("matchesTableBody");

    tbody.replaceChildren();

    renderEmptyRow(tbody, 9, "Loading matches...");

    try {

        // Updated: exclude string-based demo alias

        registeredMatches =
            await apiRequest("/matches?numericOnly=true");

        renderMatches(registeredMatches);

    } catch (error) {

        registeredMatches = [];

        tbody.replaceChildren();

        renderEmptyRow(tbody, 9, "Unable to load matches");

        showNotification(error.message, "error");
    }
}

function renderMatches(matches) {

    const tbody = el("matchesTableBody");

    tbody.replaceChildren();

    if (!matches.length) {

        renderEmptyRow(tbody, 9, "No matches available");
        return;
    }

    [...matches]
        .sort((a, b) => b.id - a.id)
        .forEach(match => {

            const row = document.createElement("tr");

            appendCell(row, match.id);
            appendCell(row, getMatchName(match));
            appendCell(row, match.matchFormat);
            appendCell(row, match.venue);
            appendCell(row, formatMatchDate(match.matchDate));

            appendStatusCell(row, match.status);

            appendCell(
                row,
                match.tossWinner
                    ? `${match.tossWinner.name} - ${match.tossDecision}`
                    : "Not recorded"
            );

            appendCell(row, match.winner?.name || "--");

            const actionCell = document.createElement("td");

            const actions = document.createElement("div");

            actions.style.display = "flex";
            actions.style.gap = "8px";
            actions.style.flexWrap = "wrap";

            if (
                ["UPCOMING", "LIVE"].includes(match.status) &&
                !match.tossWinner
            ) {

                actions.appendChild(
                    createActionButton(
                        "Record Toss",
                        () => openTossPanel(match.id)
                    )
                );
            }

            if (
                match.status === "UPCOMING" &&
                match.tossWinner
            ) {

                actions.appendChild(
                    createActionButton(
                        "Start Match",
                        button => startMatch(match.id, button)
                    )
                );
            }

            if (match.status === "LIVE") {

                const text = document.createElement("span");

                text.textContent = "Match Live";
                text.style.color = "#dc2626";
                text.style.fontWeight = "600";

                actions.appendChild(text);
            }

            if (match.status === "COMPLETED") {

                const text = document.createElement("span");

                text.textContent = "Completed";
                text.style.color = "#087f5b";
                text.style.fontWeight = "600";

                actions.appendChild(text);
            }

            if (!actions.childElementCount) {
                actions.textContent = "--";
            }

            actionCell.appendChild(actions);

            row.appendChild(actionCell);

            tbody.appendChild(row);
        });
}

// ==========================================
// TOSS MANAGEMENT
// ==========================================

function openTossPanel(matchId) {

    const match = registeredMatches.find(
        item => item.id === matchId
    );

    if (
        !match ||
        match.tossWinner ||
        !["UPCOMING", "LIVE"].includes(match.status)
    ) {

        showNotification(
            "Toss cannot be recorded for this match",
            "error"
        );

        return;
    }

    el("tossMatchId").value = match.id;
    el("tossDecision").value = "BAT";

    populateTeamDropdown(
        el("tossWinner"),
        [match.team1, match.team2],
        "Select Toss Winner"
    );

    const panel = el("tossPanel");

    panel.hidden = false;

    panel.scrollIntoView({
        behavior: "smooth",
        block: "center"
    });
}

function closeTossPanel() {

    el("tossPanel").hidden = true;

    el("tossForm").reset();

    el("tossMatchId").value = "";
}

async function recordToss(event) {

    event.preventDefault();

    const form = event.currentTarget;

    if (form.dataset.submitting === "true") return;

    const button = form.querySelector('button[type="submit"]');

    const matchId = Number(el("tossMatchId").value);
    const winnerId = Number(el("tossWinner").value);

    const decision = el("tossDecision").value;

    const match = registeredMatches.find(
        item => item.id === matchId
    );

    if (
        !match ||
        ![match.team1.id, match.team2.id].includes(winnerId) ||
        !["BAT", "BOWL"].includes(decision)
    ) {

        showNotification("Invalid toss information", "error");

        return;
    }

    form.dataset.submitting = "true";

    button.disabled = true;
    button.textContent = "Saving Toss...";

    try {

        await apiRequest(`/matches/${matchId}/toss`, {
            method: "PUT",

            body: JSON.stringify({
                tossWinnerId: winnerId,
                tossDecision: decision
            })
        });

        closeTossPanel();

        showNotification("Toss recorded successfully!");

        await Promise.all([
            loadMatches(),
            loadDashboard()
        ]);

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        delete form.dataset.submitting;

        button.disabled = false;
        button.textContent = "Save Toss";
    }
}

async function startMatch(matchId, button) {

    const match = registeredMatches.find(
        item => item.id === matchId
    );

    if (
        !match ||
        match.status !== "UPCOMING" ||
        !match.tossWinner
    ) {

        showNotification("Match cannot be started", "error");

        return;
    }

    if (!confirm(
        `Start ${getMatchName(match)}?\n\n` +
        "The match will become LIVE."
    )) return;

    button.disabled = true;
    button.textContent = "Starting...";

    try {

        await apiRequest(`/matches/${matchId}/start`, {
            method: "PUT"
        });

        showNotification("Match started successfully!");

        await Promise.all([
            loadMatches(),
            loadDashboard()
        ]);

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        button.disabled = false;
        button.textContent = "Start Match";
    }
}

// ==========================================
// INNINGS MANAGEMENT
// ==========================================

async function loadInningsManagement() {

    if (inningsBusy) return;

    const select = el("inningsMatch");

    const selectedValue = select.value;

    const version = ++inningsRequestVersion;

    select.disabled = true;

    resetInningsFields();

    try {

        const matches = await apiRequest("/matches/status/LIVE");

        if (version !== inningsRequestVersion) return;

        inningsLiveMatches = matches;

        populateDropdown(
            select,
            matches,

            matches.length
                ? "Select Live Match"
                : "No live matches available",

            match =>
                `${getMatchName(match)} - ` +
                `${match.matchFormat} (ID: ${match.id})`,

            selectedValue
        );

        await handleInningsMatchChange();

    } catch (error) {

        if (version !== inningsRequestVersion) return;

        inningsLiveMatches = [];
        registeredInnings = [];

        populateDropdown(
            select,
            [],
            "Unable to load live matches",
            getMatchName
        );

        resetInningsFields();

        showInningsMessage(error.message, true);

        showNotification(error.message, "error");
    }
}

function resetInningsFields() {

    el("inningsNumber").value = "";

    el("inningsMatchInfo").hidden = true;

    el("createInningsBtn").disabled = true;

    populateTeamDropdown(
        el("inningsBattingTeam"),
        [],
        "Batting Team"
    );

    populateTeamDropdown(
        el("inningsBowlingTeam"),
        [],
        "Bowling Team"
    );

    el("inningsBattingTeam").disabled = true;
    el("inningsBowlingTeam").disabled = true;

    const tbody = el("inningsTableBody");

    tbody.replaceChildren();

    renderEmptyRow(
        tbody,
        11,
        "Select a live match to view innings."
    );

    showInningsMessage("Select a live match to continue.");
}

async function handleInningsMatchChange() {

    const version = ++inningsRequestVersion;

    resetInningsFields();

    registeredInnings = [];

    const matchId = Number(el("inningsMatch").value);

    if (!matchId) return;

    const match = inningsLiveMatches.find(
        item => item.id === matchId
    );

    if (!match) {
        showInningsMessage("Match not found", true);
        return;
    }

    displayInningsMatchInfo(match);

    const tbody = el("inningsTableBody");

    tbody.replaceChildren();

    renderEmptyRow(tbody, 11, "Loading innings...");

    showInningsMessage("Checking existing innings...");

    try {

        const innings = await apiRequest(
            `/innings/match/${matchId}`
        );

        if (version !== inningsRequestVersion) return;

        registeredInnings = [...innings].sort(
            (a, b) => a.inningsNumber - b.inningsNumber
        );

        renderInnings(registeredInnings);

        prepareNextInnings(match, registeredInnings);

    } catch (error) {

        if (version !== inningsRequestVersion) return;

        tbody.replaceChildren();

        renderEmptyRow(tbody, 11, "Unable to load innings");

        showInningsMessage(error.message, true);

        showNotification(error.message, "error");
    }
}

function displayInningsMatchInfo(match) {

    el("inningsMatchInfo").hidden = false;

    el("inningsVenue").textContent =
        `Venue: ${match.venue || "--"}`;

    const toss = match.tossWinner

        ? `${match.tossWinner.name} won and elected to ${
            match.tossDecision === "BAT"
                ? "bat"
                : "bowl"
        }`

        : "Toss not recorded";

    el("inningsToss").textContent = `Toss: ${toss}`;

    const status = el("inningsMatchStatus");

    status.textContent = `Match Status: ${match.status}`;

    status.style.color = "#dc2626";
    status.style.fontWeight = "600";
}

function prepareNextInnings(match, inningsList) {

    const button = el("createInningsBtn");

    button.disabled = true;

    if (!["T20", "ODI"].includes(match.matchFormat)) {

        showInningsMessage(
            "Automatic innings management currently " +
            "supports T20 and ODI only.",
            true
        );

        return;
    }

    if (match.status !== "LIVE") {

        showInningsMessage("Match must be LIVE", true);

        return;
    }

    if (
        !match.tossWinner ||
        !["BAT", "BOWL"].includes(match.tossDecision)
    ) {

        showInningsMessage(
            "Record the toss before creating innings.",
            true
        );

        return;
    }

    const activeInnings = inningsList.find(
        innings => innings.status === "IN_PROGRESS"
    );

    if (activeInnings) {

        el("inningsNumber").value =
            activeInnings.inningsNumber;

        setInningsTeams(
            match,
            activeInnings.battingTeam.id,
            activeInnings.bowlingTeam.id
        );

        showInningsMessage(
            `Innings ${activeInnings.inningsNumber} ` +
            "is already in progress."
        );

        return;
    }

    const firstInnings = inningsList.find(
        innings => innings.inningsNumber === 1
    );

    const secondInnings = inningsList.find(
        innings => innings.inningsNumber === 2
    );

    if (secondInnings) {

        showInningsMessage(
            "Both innings have already been created."
        );

        return;
    }

    let inningsNumber;
    let battingTeam;
    let bowlingTeam;

    if (!firstInnings) {

        inningsNumber = 1;

        const tossWinnerId = match.tossWinner.id;

        const otherTeam =
            match.team1.id === tossWinnerId
                ? match.team2
                : match.team1;

        if (match.tossDecision === "BAT") {

            battingTeam = match.tossWinner;
            bowlingTeam = otherTeam;

        } else {

            battingTeam = otherTeam;
            bowlingTeam = match.tossWinner;
        }

    } else {

        if (firstInnings.status !== "COMPLETED") {

            showInningsMessage(
                "First innings must be completed.",
                true
            );

            return;
        }

        inningsNumber = 2;

        battingTeam = firstInnings.bowlingTeam;
        bowlingTeam = firstInnings.battingTeam;
    }

    el("inningsNumber").value = inningsNumber;

    setInningsTeams(match, battingTeam.id, bowlingTeam.id);

    button.disabled = false;

    showInningsMessage(
        `Ready to create innings ${inningsNumber}.`
    );
}

function setInningsTeams(match, battingId, bowlingId) {

    const batting = el("inningsBattingTeam");
    const bowling = el("inningsBowlingTeam");

    const teams = [match.team1, match.team2];

    populateTeamDropdown(
        batting,
        teams,
        "Batting Team",
        String(battingId)
    );

    populateTeamDropdown(
        bowling,
        teams,
        "Bowling Team",
        String(bowlingId)
    );

    batting.disabled = true;
    bowling.disabled = true;
}

async function createInnings(event) {

    event.preventDefault();

    if (inningsBusy) return;

    const form = event.currentTarget;

    const button = el("createInningsBtn");

    if (button.disabled) return;

    const matchSelect = el("inningsMatch");
    const refreshButton = el("refreshInnings");

    const matchId = Number(matchSelect.value);

    const inningsNumber =
        Number(el("inningsNumber").value);

    const battingId =
        Number(el("inningsBattingTeam").value);

    const bowlingId =
        Number(el("inningsBowlingTeam").value);

    const match = inningsLiveMatches.find(
        item => item.id === matchId
    );

    if (
        !match ||
        match.status !== "LIVE" ||
        !["T20", "ODI"].includes(match.matchFormat) ||
        ![1, 2].includes(inningsNumber) ||
        !battingId ||
        !bowlingId ||
        battingId === bowlingId ||
        ![match.team1.id, match.team2.id].includes(battingId) ||
        ![match.team1.id, match.team2.id].includes(bowlingId)
    ) {

        showNotification("Invalid innings information", "error");

        return;
    }

    if (registeredInnings.some(
        item => item.inningsNumber === inningsNumber
    )) {

        showNotification("Innings already exists", "error");

        return;
    }

    if (registeredInnings.some(
        item => item.status === "IN_PROGRESS"
    )) {

        showNotification(
            "An innings is already in progress",
            "error"
        );

        return;
    }

    const request = {

        match: {
            id: matchId
        },

        inningsNumber: inningsNumber,

        battingTeam: {
            id: battingId
        },

        bowlingTeam: {
            id: bowlingId
        }
    };

    inningsBusy = true;

    form.dataset.submitting = "true";

    button.disabled = true;
    button.textContent = "Creating Innings...";

    matchSelect.disabled = true;
    refreshButton.disabled = true;

    try {

        await apiRequest("/innings", {
            method: "POST",
            body: JSON.stringify(request)
        });

        showNotification("Innings created successfully!");

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        inningsBusy = false;

        delete form.dataset.submitting;

        button.textContent = "Create Innings";

        refreshButton.disabled = false;

        await loadInningsManagement();
    }
}

function renderInnings(inningsList) {

    const tbody = el("inningsTableBody");

    tbody.replaceChildren();

    if (!inningsList.length) {

        renderEmptyRow(
            tbody,
            11,
            "No innings created for this match."
        );

        return;
    }

    inningsList.forEach(innings => {

        const row = document.createElement("tr");

        appendCell(row, innings.id);
        appendCell(row, getMatchName(innings.match));
        appendCell(row, innings.inningsNumber);
        appendCell(row, innings.battingTeam?.name);
        appendCell(row, innings.bowlingTeam?.name);

        appendCell(
            row,
            `${innings.totalRuns}/${innings.totalWickets}`
        );

        appendCell(row, innings.overs || "0.0");
        appendCell(row, innings.extras ?? 0);

        appendCell(
            row,
            Number(innings.runRate ?? 0).toFixed(2)
        );

        appendStatusCell(row, innings.status);

        const actionCell = document.createElement("td");

        const limitedOvers = ["T20", "ODI"].includes(
            innings.match?.matchFormat
        );

        if (
            innings.status === "IN_PROGRESS" &&
            innings.match?.status === "LIVE" &&
            limitedOvers &&
            innings.inningsNumber === 1
        ) {

            actionCell.appendChild(
                createActionButton(
                    "Complete Innings",
                    button => completeInnings(innings.id, button)
                )
            );

        } else if (
            innings.status === "IN_PROGRESS" &&
            innings.inningsNumber === 2 &&
            limitedOvers
        ) {

            actionCell.textContent = "Complete through scoring";

        } else if (innings.status === "COMPLETED") {

            actionCell.textContent = "Completed";
            actionCell.style.color = "#087f5b";

        } else {

            actionCell.textContent = "--";
        }

        row.appendChild(actionCell);

        tbody.appendChild(row);
    });
}

async function completeInnings(inningsId, button) {

    if (inningsBusy) return;

    const innings = registeredInnings.find(
        item => item.id === inningsId
    );

    if (
        !innings ||
        innings.status !== "IN_PROGRESS" ||
        innings.inningsNumber !== 1 ||
        !["T20", "ODI"].includes(innings.match?.matchFormat)
    ) {

        showNotification(
            "This innings cannot be manually completed.",
            "error"
        );

        return;
    }

    if (!confirm(
        `Complete innings ${innings.inningsNumber}?\n\n` +
        `Current score: ${innings.totalRuns}/` +
        `${innings.totalWickets}\n\n` +
        "This will end the innings."
    )) return;

    inningsBusy = true;

    const select = el("inningsMatch");
    const refresh = el("refreshInnings");

    button.disabled = true;
    button.textContent = "Completing...";

    select.disabled = true;
    refresh.disabled = true;

    try {

        await apiRequest(`/innings/${inningsId}/complete`, {
            method: "PUT"
        });

        showNotification("Innings completed successfully!");

    } catch (error) {

        showNotification(error.message, "error");

    } finally {

        inningsBusy = false;

        refresh.disabled = false;

        await loadInningsManagement();
    }
}

function showInningsMessage(message, error = false) {

    const element = el("inningsMessage");

    element.textContent = message;

    element.style.color = error
        ? "#dc2626"
        : "#64748b";
}

// ==========================================
// LIVE SCORING MANAGEMENT
// ==========================================

function setupScoringListeners() {

    el("refreshScoring").addEventListener(
        "click",
        loadScoringManagement
    );

    el("scoringMatch").addEventListener(
        "change",
        () => handleScoringMatchChange()
    );

    el("scoringInnings").addEventListener(
        "change",
        handleScoringInningsChange
    );

    el("scoringForm").addEventListener(
        "submit",
        submitScoringDelivery
    );

    el("resetDeliveryBtn").addEventListener(
        "click",
        resetScoringDelivery
    );

    document.querySelectorAll("#scoringManagement .run-btn")
        .forEach(button => {

            button.addEventListener("click", () => {

                if (scoringBusy || scoringLoading) return;

                selectScoringRuns(Number(button.dataset.runs));
            });
        });

    el("scoringExtraType").addEventListener(
        "change",
        handleScoringExtraChange
    );

    el("scoringExtraRuns").addEventListener(
        "input",
        updateScoringPreview
    );

    el("scoringWicket").addEventListener(
        "change",
        handleScoringWicketChange
    );

    el("scoringWicketType").addEventListener(
        "change",
        updateScoringPreview
    );

    el("scoringBatsman").addEventListener(
        "change",
        updateScoringPreview
    );

    el("scoringBowler").addEventListener(
        "change",
        updateScoringPreview
    );
}

function showScoringMessage(message, error = false) {

    const element = el("scoringMessage");

    element.textContent = message;

    element.style.color = error
        ? "#dc2626"
        : "#64748b";
}

function clearScoringInterface() {

    activeScoringInnings = null;

    el("liveScoringBoard").hidden = true;
    el("scoringForm").hidden = true;
    el("scoringHistory").hidden = true;

    el("submitDeliveryBtn").disabled = true;

    populateDropdown(
        el("scoringBatsman"),
        [],
        "Select Batsman",
        player => player.name
    );

    populateDropdown(
        el("scoringBowler"),
        [],
        "Select Bowler",
        player => player.name
    );

    resetScoringDelivery();
}

async function loadScoringManagement() {

    if (scoringBusy || scoringLoading) return;

    const version = ++scoringRequestVersion;

    const select = el("scoringMatch");

    const previousMatch = select.value;

    const previousInnings =
        el("scoringInnings").value;

    scoringLoading = true;

    select.disabled = true;

    el("refreshScoring").disabled = true;

    clearScoringInterface();

    populateDropdown(
        el("scoringInnings"),
        [],
        "Select Innings",
        innings => innings.inningsNumber
    );

    showScoringMessage("Loading live matches...");

    try {

        const matches = await apiRequest("/matches/status/LIVE");

        if (version !== scoringRequestVersion) return;

        scoringMatches = matches;

        populateDropdown(
            select,
            matches,

            matches.length
                ? "Select Live Match"
                : "No live matches available",

            match =>
                `${getMatchName(match)} - ` +
                `${match.matchFormat} (ID: ${match.id})`,

            previousMatch
        );

        if (!matches.length) {

            showScoringMessage("No live matches available.");

            return;
        }

        showScoringMessage(
            "Select a live match to start scoring."
        );

    } catch (error) {

        scoringMatches = [];

        populateDropdown(
            select,
            [],
            "Unable to load matches",
            getMatchName
        );

        showScoringMessage(error.message, true);

        showNotification(error.message, "error");

    } finally {

        scoringLoading = false;

        el("refreshScoring").disabled = false;
    }

    if (select.value) {

        await handleScoringMatchChange(previousInnings);
    }
}

async function handleScoringMatchChange(previousInnings = "") {

    if (scoringBusy) return;

    const version = ++scoringRequestVersion;

    const matchId = Number(el("scoringMatch").value);

    const select = el("scoringInnings");

    clearScoringInterface();

    scoringInningsList = [];

    populateDropdown(
        select,
        [],
        "Select Innings",
        innings => innings.inningsNumber
    );

    if (!matchId) {

        scoringLoading = false;

        showScoringMessage(
            "Select a live match to start scoring."
        );

        return;
    }

    scoringLoading = true;

    showScoringMessage("Loading innings...");

    try {

        const innings = await apiRequest(
            `/innings/match/${matchId}`
        );

        if (version !== scoringRequestVersion) return;

        scoringInningsList = innings;

        const activeInnings = innings.filter(
            item => item.status === "IN_PROGRESS"
        );

        populateDropdown(
            select,
            activeInnings,

            activeInnings.length
                ? "Select Active Innings"
                : "No active innings",

            item =>
                `Innings ${item.inningsNumber} - ` +
                `${item.battingTeam?.name} ` +
                `(ID: ${item.id})`,

            previousInnings
        );

        if (!activeInnings.length) {

            showScoringMessage(
                "No active innings. Create an innings first."
            );

            return;
        }

        if (activeInnings.length === 1) {

            select.value = String(activeInnings[0].id);
        }

        showScoringMessage("Select an active innings.");

    } catch (error) {

        if (version !== scoringRequestVersion) return;

        showScoringMessage(error.message, true);

        showNotification(error.message, "error");

    } finally {

        if (version === scoringRequestVersion) {

            scoringLoading = false;
        }
    }

    if (version === scoringRequestVersion && select.value) {

        await handleScoringInningsChange();
    }
}

async function handleScoringInningsChange() {

    if (scoringBusy) return;

    const version = ++scoringRequestVersion;

    const inningsId = Number(el("scoringInnings").value);

    clearScoringInterface();

    if (!inningsId) {

        scoringLoading = false;

        showScoringMessage(
            "Select an active innings."
        );

        return;
    }

    scoringLoading = true;

    showScoringMessage("Loading scoreboard and players...");

    try {

        const innings = await apiRequest(`/innings/${inningsId}`);

        if (version !== scoringRequestVersion) return;

        if (
            innings.status !== "IN_PROGRESS" ||
            innings.match?.status !== "LIVE"
        ) {

            throw new Error(
                "This innings is no longer active."
            );
        }

        const [batsmen, bowlers, balls] =
            await Promise.all([

                apiRequest(
                    `/players/team/${innings.battingTeam.id}`
                ),

                apiRequest(
                    `/players/team/${innings.bowlingTeam.id}`
                ),

                apiRequest(
                    `/balls/innings/${inningsId}`
                )
            ]);

        if (version !== scoringRequestVersion) return;

        activeScoringInnings = innings;

        populateDropdown(
            el("scoringBatsman"),
            batsmen,
            "Select Batsman",
            player => player.name
        );

        populateDropdown(
            el("scoringBowler"),
            bowlers,
            "Select Bowler",
            player => player.name
        );

        renderScoringBoard(innings);

        renderScoringHistory(balls);

        el("scoringForm").hidden = false;

        if (!batsmen.length || !bowlers.length) {

            showScoringMessage(
                "Register players for both teams " +
                "before scoring.",
                true
            );

        } else {

            showScoringMessage("Ready to record deliveries.");
        }

    } catch (error) {

        if (version !== scoringRequestVersion) return;

        showScoringMessage(error.message, true);

        showNotification(error.message, "error");

    } finally {

        if (version === scoringRequestVersion) {

            scoringLoading = false;

            updateScoringPreview();
        }
    }
}

// ==========================================
// LIVE SCOREBOARD
// ==========================================

function renderScoringBoard(innings) {

    el("liveScoringBoard").hidden = false;

    el("scoringMatchTitle").textContent =
        `${getMatchName(innings.match)} - ` +
        `${innings.match?.matchFormat || ""}`;

    el("scoringBattingTeam").textContent =
        `${innings.battingTeam?.name || "--"} batting`;

    el("scoringScore").textContent =
        `${innings.totalRuns}/${innings.totalWickets}` +
        ` (${innings.overs || "0.0"})`;

    el("scoringRunRate").textContent =
        Number(innings.runRate ?? 0).toFixed(2);

    el("scoringExtras").textContent =
        innings.extras ?? 0;

    const legalBalls = Number(innings.legalBalls ?? 0);

    el("scoringNextBall").textContent =
        innings.status === "IN_PROGRESS"
            ? `${Math.floor(legalBalls / 6)}.` +
            `${legalBalls % 6 + 1}`
            : "--";

    const matchStatus = innings.match?.status || "";

    el("scoringStatus").textContent =
        `Innings ${innings.inningsNumber} | ` +
        `${innings.status.replaceAll("_", " ")} | ` +
        `${matchStatus}`;

    renderScoringTarget(innings);
}

function renderScoringTarget(innings) {

    const targetElement = el("scoringTarget");

    targetElement.hidden = true;

    if (
        innings.inningsNumber !== 2 ||
        !["T20", "ODI"].includes(innings.match?.matchFormat)
    ) return;

    const firstInnings = scoringInningsList.find(
        item => item.inningsNumber === 1
    );

    if (!firstInnings) return;

    const target = firstInnings.totalRuns + 1;

    const runsRequired = Math.max(
        0,
        target - innings.totalRuns
    );

    const maximumBalls =
        innings.match.matchFormat === "T20"
            ? 120
            : 300;

    const ballsRemaining = Math.max(
        0,
        maximumBalls - innings.legalBalls
    );

    targetElement.textContent =
        `Target: ${target} | ` +
        `Need ${runsRequired} runs from ` +
        `${ballsRemaining} balls`;

    targetElement.hidden = false;
}

// ==========================================
// SCORING CONTROLS
// ==========================================

function selectScoringRuns(runs) {

    if (![0, 1, 2, 3, 4, 5, 6].includes(runs)) {
        return;
    }

    const extraType = el("scoringExtraType").value;

    if (["WIDE", "BYE", "LEG_BYE"].includes(extraType)) {
        runs = 0;
    }

    el("scoringRuns").value = runs;

    document.querySelectorAll("#scoringManagement .run-btn")
        .forEach(button => {

            const selected =
                Number(button.dataset.runs) === runs;

            button.classList.toggle("selected", selected);

            button.setAttribute(
                "aria-pressed",
                String(selected)
            );
        });

    updateScoringPreview();
}

function handleScoringExtraChange() {

    const extraType = el("scoringExtraType").value;

    const extraRuns = el("scoringExtraRuns");

    if (extraType === "NONE") {

        extraRuns.value = 0;
        extraRuns.min = 0;
        extraRuns.disabled = true;

    } else {

        extraRuns.value = 1;
        extraRuns.min = 1;
        extraRuns.disabled = false;
    }

    if (["WIDE", "BYE", "LEG_BYE"].includes(extraType)) {
        selectScoringRuns(0);
    }

    updateScoringPreview();
}

function handleScoringWicketChange() {

    const wicket = el("scoringWicket").value === "true";

    const group = el("scoringWicketTypeGroup");
    const select = el("scoringWicketType");

    group.hidden = !wicket;

    select.required = wicket;

    if (!wicket) {
        select.value = "";
    }

    updateScoringPreview();
}

// ==========================================
// VALIDATE DELIVERY
// ==========================================

function getScoringValidationError() {

    if (!activeScoringInnings) {

        return "Select an active innings.";
    }

    if (
        activeScoringInnings.status !== "IN_PROGRESS" ||
        activeScoringInnings.match?.status !== "LIVE"
    ) {

        return "This innings is no longer active.";
    }

    const batsmanId = Number(el("scoringBatsman").value);

    const bowlerId = Number(el("scoringBowler").value);

    const runs = Number(el("scoringRuns").value);

    const extraType = el("scoringExtraType").value;

    const extraRuns = Number(el("scoringExtraRuns").value);

    const wicket = el("scoringWicket").value === "true";

    const wicketType = el("scoringWicketType").value;

    if (!Number.isSafeInteger(batsmanId) || batsmanId <= 0) {

        return "Select a batsman.";
    }

    if (!Number.isSafeInteger(bowlerId) || bowlerId <= 0) {

        return "Select a bowler.";
    }

    if (batsmanId === bowlerId) {

        return "Batsman and bowler cannot be the same.";
    }

    if (![0, 1, 2, 3, 4, 5, 6].includes(runs)) {

        return "Invalid batsman runs.";
    }

    if (
        !["NONE", "WIDE", "NO_BALL", "BYE", "LEG_BYE"]
            .includes(extraType)
    ) {

        return "Invalid extra type.";
    }

    if (!Number.isSafeInteger(extraRuns) || extraRuns < 0) {

        return "Invalid extra runs.";
    }

    if (extraType === "NONE" && extraRuns !== 0) {

        return "No extra runs allowed.";
    }

    if (extraType !== "NONE" && extraRuns < 1) {

        return "Enter at least one extra run.";
    }

    if (
        ["WIDE", "BYE", "LEG_BYE"].includes(extraType) &&
        runs !== 0
    ) {

        return "Batsman runs must be zero for this extra.";
    }

    if (wicket && !wicketType) {

        return "Select a dismissal type.";
    }

    if (
        wicket &&
        extraType === "NO_BALL" &&
        wicketType !== "RUN_OUT"
    ) {

        return "This dismissal is not allowed on a no-ball.";
    }

    if (
        wicket &&
        extraType === "WIDE" &&
        !["RUN_OUT", "STUMPED", "HIT_WICKET"].includes(wicketType)
    ) {

        return "This dismissal is not allowed on a wide.";
    }

    if (
        wicket &&
        wicketType !== "RUN_OUT" &&
        runs > 0
    ) {

        return "Batsman runs are invalid for this dismissal.";
    }

    return null;
}

// ==========================================
// DELIVERY PREVIEW
// ==========================================

function updateScoringPreview() {

    const runs = Number(el("scoringRuns").value);

    const extraType = el("scoringExtraType").value;

    const extraRuns = Number(el("scoringExtraRuns").value);

    const wicket = el("scoringWicket").value === "true";

    const wicketType = el("scoringWicketType").value;

    let preview = `Selected Delivery: ${runs} Batsman Runs`;

    if (extraType !== "NONE") {

        preview +=
            ` + ${extraRuns} ` +
            extraType.replaceAll("_", " ");
    }

    if (wicket) {

        preview +=
            ` | WICKET: ${wicketType || "Select Dismissal"}`;
    }

    preview += ` | Total Runs: ${runs + extraRuns}`;

    const error = getScoringValidationError();

    if (error) {

        preview += ` | ${error}`;
    }

    el("scoringDeliveryPreview").textContent = preview;

    el("submitDeliveryBtn").disabled =
        scoringBusy ||
        scoringLoading ||
        Boolean(error);
}

function resetScoringDelivery() {

    el("scoringExtraType").value = "NONE";

    el("scoringExtraRuns").value = 0;
    el("scoringExtraRuns").min = 0;
    el("scoringExtraRuns").disabled = true;

    el("scoringWicket").value = "false";

    el("scoringWicketType").value = "";
    el("scoringWicketType").required = false;

    el("scoringWicketTypeGroup").hidden = true;

    el("scoringCommentary").value = "";

    selectScoringRuns(0);
}

// ==========================================
// GENERATE LOCAL COMMENTARY
// ==========================================

function generateScoringCommentary() {

    const batsmanSelect = el("scoringBatsman");

    const bowlerSelect = el("scoringBowler");

    const batsman =
        batsmanSelect.selectedOptions[0]?.textContent ||
        "Batsman";

    const bowler =
        bowlerSelect.selectedOptions[0]?.textContent ||
        "Bowler";

    const runs = Number(el("scoringRuns").value);

    const extraType = el("scoringExtraType").value;

    const extraRuns = Number(el("scoringExtraRuns").value);

    const wicket = el("scoringWicket").value === "true";

    const wicketType = el("scoringWicketType").value;

    const prefix = `${bowler} to ${batsman}, `;

    let commentary;

    if (runs === 4) {

        commentary = "FOUR!";

    } else if (runs === 6) {

        commentary = "SIX!";

    } else if (runs === 0) {

        commentary = "No batsman runs.";

    } else {

        commentary =
            `${runs} run${runs === 1 ? "" : "s"}.`;
    }

    if (extraType !== "NONE") {

        commentary +=
            ` ${extraRuns} ` +
            extraType.replaceAll("_", " ").toLowerCase() +
            ".";
    }

    if (wicket) {

        commentary +=
            ` WICKET! ${wicketType.replaceAll("_", " ")}.`;
    }

    return prefix + commentary;
}

// ==========================================
// LOCK AND UNLOCK SCORING CONTROLS
// ==========================================

function lockScoringControls(locked) {

    el("scoringMatch").disabled =
        locked || !scoringMatches.length;

    el("scoringInnings").disabled =
        locked ||
        el("scoringInnings").options.length <= 1;

    el("refreshScoring").disabled = locked;

    el("scoringBatsman").disabled =
        locked ||
        el("scoringBatsman").options.length <= 1;

    el("scoringBowler").disabled =
        locked ||
        el("scoringBowler").options.length <= 1;

    el("scoringExtraType").disabled = locked;

    el("scoringExtraRuns").disabled =
        locked ||
        el("scoringExtraType").value === "NONE";

    el("scoringWicket").disabled = locked;

    el("scoringWicketType").disabled = locked;

    el("scoringCommentary").disabled = locked;

    el("resetDeliveryBtn").disabled = locked;

    document.querySelectorAll("#scoringManagement .run-btn")
        .forEach(button => {

            button.disabled = locked;
        });

    updateScoringPreview();
}

// ==========================================
// SUBMIT DELIVERY
// ==========================================

async function submitScoringDelivery(event) {

    event.preventDefault();

    if (scoringBusy || scoringLoading) return;

    const validationError = getScoringValidationError();

    if (validationError) {

        showNotification(validationError, "error");

        return;
    }

    const inningsId = activeScoringInnings.id;

    const batsmanId = Number(el("scoringBatsman").value);

    const bowlerId = Number(el("scoringBowler").value);

    const wicket = el("scoringWicket").value === "true";

    const commentary = el("scoringCommentary").value.trim();

    const delivery = {

        innings: {
            id: inningsId
        },

        batsman: {
            id: batsmanId
        },

        bowler: {
            id: bowlerId
        },

        runs: Number(el("scoringRuns").value),

        extraRuns: Number(el("scoringExtraRuns").value),

        extraType: el("scoringExtraType").value,

        wicket: wicket,

        wicketType: wicket
            ? el("scoringWicketType").value
            : null,

        commentary: commentary ||
            generateScoringCommentary()
    };

    scoringBusy = true;

    const button = el("submitDeliveryBtn");

    button.textContent = "Recording Delivery...";

    lockScoringControls(true);

    let deliverySaved = false;

    try {

        await apiRequest("/balls", {
            method: "POST",
            body: JSON.stringify(delivery)
        });

        deliverySaved = true;

        resetScoringDelivery();

        showNotification("Delivery recorded successfully!");

        await refreshCurrentScoringInnings(inningsId);

        if (wicket) {

            el("scoringBatsman").value = "";
        }

        await loadDashboard();

    } catch (error) {

        if (deliverySaved) {

            showScoringMessage(
                "Delivery saved, but score refresh failed. " +
                "Refresh before recording another delivery.",
                true
            );

        } else {

            showScoringMessage(
                "Delivery submission failed or could not " +
                "be confirmed. Refresh before retrying.",
                true
            );
        }

        activeScoringInnings = null;

        showNotification(error.message, "error");

    } finally {

        scoringBusy = false;

        button.textContent = "Submit Delivery";

        lockScoringControls(false);
    }
}

// ==========================================
// REFRESH SCOREBOARD AFTER DELIVERY
// ==========================================

async function refreshCurrentScoringInnings(inningsId) {

    const [innings, balls] =
        await Promise.all([

            apiRequest(`/innings/${inningsId}`),

            apiRequest(`/balls/innings/${inningsId}`)
        ]);

    activeScoringInnings = innings;

    renderScoringBoard(innings);

    renderScoringHistory(balls);

    if (innings.match?.status === "COMPLETED") {

        el("scoringForm").hidden = true;

        const winner = innings.match?.winner?.name;

        showScoringMessage(
            winner
                ? `Match completed. ${winner} won!`
                : "Match completed."
        );

        activeScoringInnings = null;

        return;
    }

    if (innings.status === "COMPLETED") {

        el("scoringForm").hidden = true;

        showScoringMessage(
            "Innings completed. Open Innings Management " +
            "to continue the match."
        );

        activeScoringInnings = null;

        return;
    }

    showScoringMessage(
        "Score updated. Ready for the next delivery."
    );
}

// ==========================================
// DELIVERY LABELS
// ==========================================

function getScoringBallLabel(ball) {

    let label;

    if (ball.extraType === "WIDE") {

        label = `${ball.extraRuns}Wd`;

    } else if (ball.extraType === "NO_BALL") {

        label = `${ball.extraRuns}Nb`;

        if (ball.runs > 0) {

            label += `+${ball.runs}`;
        }

    } else if (ball.extraType === "BYE") {

        label = `${ball.extraRuns}B`;

    } else if (ball.extraType === "LEG_BYE") {

        label = `${ball.extraRuns}Lb`;

    } else {

        label = String(ball.runs ?? 0);
    }

    if (ball.wicket) {

        label = label === "0"
            ? "W"
            : `${label}+W`;
    }

    return label;
}

// ==========================================
// SCORING HISTORY
// ==========================================

function renderScoringHistory(balls) {

    el("scoringHistory").hidden = false;

    const container = el("scoringRecentBalls");

    const tbody = el("scoringBallsTableBody");

    container.replaceChildren();

    tbody.replaceChildren();

    if (!balls.length) {

        container.textContent =
            "No deliveries recorded yet.";

        renderEmptyRow(
            tbody,
            7,
            "No deliveries recorded yet."
        );

        return;
    }

    const sortedBalls = [...balls].sort(
        (a, b) => a.id - b.id
    );

    sortedBalls.slice(-12).forEach(ball => {

        const item = document.createElement("span");

        item.className = "ball-chip";

        item.textContent = getScoringBallLabel(ball);

        item.style.display = "inline-flex";
        item.style.alignItems = "center";
        item.style.justifyContent = "center";

        item.style.minWidth = "38px";
        item.style.height = "38px";
        item.style.padding = "0 8px";
        item.style.margin = "4px";

        item.style.borderRadius = "20px";
        item.style.fontWeight = "600";

        item.style.background = "#e2e8f0";
        item.style.color = "#334155";

        if (ball.wicket) {

            item.style.background = "#dc2626";
            item.style.color = "#ffffff";

        } else if (ball.extraType !== "NONE") {

            item.style.background = "#fef3c7";
            item.style.color = "#92400e";

        } else if (ball.runs === 4) {

            item.style.background = "#2563eb";
            item.style.color = "#ffffff";

        } else if (ball.runs === 6) {

            item.style.background = "#087f5b";
            item.style.color = "#ffffff";
        }

        container.appendChild(item);
    });

    [...sortedBalls]
        .reverse()
        .slice(0, 30)
        .forEach(ball => {

            const row = document.createElement("tr");

            appendCell(
                row,
                `${ball.overNumber}.${ball.ballNumber}`
            );

            appendCell(row, ball.batsman?.name);

            appendCell(row, ball.bowler?.name);

            appendCell(row, ball.runs ?? 0);

            appendCell(
                row,
                ball.extraType === "NONE"
                    ? "--"
                    : `${ball.extraType} (${ball.extraRuns})`
            );

            appendCell(
                row,
                ball.wicket
                    ? ball.wicketType || "WICKET"
                    : "--"
            );

            appendCell(row, ball.commentary || "--");

            tbody.appendChild(row);
        });
}

// ==========================================
// COMMON HELPER FUNCTIONS
// ==========================================

function populateDropdown(
    select,
    items,
    placeholder,
    labelFunction,
    selectedValue = ""
) {

    select.replaceChildren();

    const defaultOption = document.createElement("option");

    defaultOption.value = "";

    defaultOption.textContent = placeholder;

    select.appendChild(defaultOption);

    items.forEach(item => {

        const option = document.createElement("option");

        option.value = String(item.id);

        option.textContent = labelFunction(item);

        select.appendChild(option);
    });

    if (items.some(
        item => String(item.id) === String(selectedValue)
    )) {

        select.value = String(selectedValue);
    }

    select.disabled = items.length === 0;
}

function populateTeamDropdown(
    select,
    teams,
    placeholder,
    selectedValue = ""
) {

    populateDropdown(
        select,
        teams,
        placeholder,
        team => team.name,
        selectedValue
    );
}

function getMatchName(match) {

    return `${match?.team1?.name || "TBD"} vs ${
        match?.team2?.name || "TBD"
    }`;
}

function createActionButton(text, handler) {

    const button = document.createElement("button");

    button.type = "button";

    button.className = "btn btn-primary";

    button.textContent = text;

    button.style.fontSize = "12px";

    button.style.padding = "8px 12px";

    button.addEventListener("click", () => {

        handler(button);
    });

    return button;
}

function formatMatchDate(value) {

    if (!value) return "--";

    const date = new Date(value);

    if (Number.isNaN(date.getTime())) {

        return String(value);
    }

    return date.toLocaleString("en-IN", {

        day: "2-digit",

        month: "short",

        year: "numeric",

        hour: "2-digit",

        minute: "2-digit",

        hour12: true
    });
}

function appendStatusCell(row, matchStatus) {

    const cell = document.createElement("td");

    const badge = document.createElement("span");

    const status = String(matchStatus || "UNKNOWN");

    badge.className =
        "status-badge status-" +
        status.toLowerCase().replaceAll("_", "-");

    badge.textContent =
        status.replaceAll("_", " ");

    if (status === "IN_PROGRESS") {

        badge.style.background = "#dcfce7";

        badge.style.color = "#166534";

        badge.style.padding = "5px 10px";

        badge.style.borderRadius = "20px";

        badge.style.fontSize = "11px";

        badge.style.fontWeight = "600";
    }

    cell.appendChild(badge);

    row.appendChild(cell);
}

function appendCell(row, value) {

    const cell = document.createElement("td");

    cell.textContent = value ?? "--";

    row.appendChild(cell);
}

function renderEmptyRow(tbody, colspan, message) {

    const row = document.createElement("tr");

    const cell = document.createElement("td");

    cell.colSpan = colspan;

    cell.className = "empty-state";

    cell.textContent = message;

    row.appendChild(cell);

    tbody.appendChild(row);
}

// ==========================================
// NOTIFICATIONS
// ==========================================

function showNotification(message, type = "success") {

    const notification = el("notification");

    clearTimeout(notificationTimer);

    notification.textContent = message;

    notification.className =
        `notification ${type}`;

    notification.hidden = false;

    notificationTimer = setTimeout(() => {

        notification.hidden = true;

    }, 5000);
}