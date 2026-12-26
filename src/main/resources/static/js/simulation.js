// KRIKBUZZ LIVE - ADMIN MATCH SIMULATOR
(() => {
    "use strict";

    const $ = id => document.getElementById(id);
    const nav = document.querySelector(".navigation");
    const footer = document.querySelector(".main-content .footer");

    if (!nav || !footer || $("simulation")) return;

    // Add the simulator before admin.js initializes navigation.
    nav.insertAdjacentHTML("beforeend", `
        <button type="button" class="nav-link"
                data-section="simulation">
            ⚡ Match Simulator
        </button>
    `);

    footer.insertAdjacentHTML("beforebegin", `
        <section id="simulation" class="page-section" hidden>

            <div class="panel">
                <div class="panel-header">
                    <h2>Automatic Match Simulator</h2>
                    <strong id="simStatus">CONNECTING</strong>
                </div>

                <p>
                    Create a fictional T20 demonstration match
                    and automatically generate live deliveries.
                </p>

                <div style="margin: 20px 0;">
                    <button id="simCreate" type="button"
                            class="btn btn-primary" disabled>
                        + Create Demo Match
                    </button>
                    <button id="simRefresh" type="button"
                            class="btn btn-secondary">
                        Refresh Status
                    </button>
                </div>

                <h2 id="simMatchName">No demo match selected</h2>
                <p id="simMatchId">Match ID: --</p>

                <div class="stats-grid" style="margin: 20px 0;">
                    <div class="stat-card">
                        <span>Score</span>
                        <h2 id="simScore">0/0</h2>
                    </div>
                    <div class="stat-card">
                        <span>Overs</span>
                        <h2 id="simOvers">0.0</h2>
                    </div>
                    <div class="stat-card">
                        <span>Innings</span>
                        <h2 id="simInnings">--</h2>
                    </div>
                    <div class="stat-card">
                        <span>Deliveries Generated</span>
                        <h2 id="simDeliveries">0</h2>
                    </div>
                </div>

                <div class="form-grid">
                    <div class="form-group">
                        <label for="simSpeed">Time per delivery</label>
                        <select id="simSpeed" disabled>
                            <option value="250">0.25 seconds</option>
                            <option value="500" selected>0.5 seconds</option>
                            <option value="1000">1 second</option>
                            <option value="2000">2 seconds</option>
                            <option value="5000">5 seconds</option>
                        </select>
                    </div>

                    <div class="form-group">
                        <label for="simSeed">Random seed (optional)</label>
                        <input id="simSeed" type="number"
                               min="0" max="2147483647" step="1"
                               placeholder="Random simulation" disabled>
                    </div>
                </div>

                <div style="display:flex; gap:12px; flex-wrap:wrap;
                            margin:20px 0;">
                    <button id="simStart" type="button"
                            class="btn btn-primary" disabled>▶ Start</button>

                    <button id="simPause" type="button"
                            class="btn btn-secondary" disabled>Ⅱ Pause</button>

                    <button id="simResume" type="button"
                            class="btn btn-primary" disabled>▶ Resume</button>

                    <button id="simStop" type="button"
                            class="btn btn-secondary" disabled>■ Stop</button>
                </div>

                <div style="padding:16px; background:#f3f8f6;
                            border-radius:8px;">
                    <strong>Latest update</strong>
                    <p id="simMessage">Waiting for simulation.</p>
                </div>

                <p id="simFeedback" role="status"
                   style="margin-top:14px;" aria-live="polite"></p>

                <p style="margin-top:14px; color:#64748b;">
                    Do not manually score a match while its simulator
                    is running or paused. Stopping retains saved deliveries.
                    Create a fresh demo to start again.
                </p>
            </div>
        </section>
    `);

    const section = $("simulation");
    const storageKey = "krikbuzz_demo_simulator";

    let demo = null;
    let snapshot = null;
    let statusKnown = false;
    let busy = false;
    let polling = false;
    let revision = 0;

    try {
        const saved = JSON.parse(sessionStorage.getItem(storageKey));
        if (saved && Number.isSafeInteger(saved.matchId)) demo = saved;
    } catch (_) {
        // Ignore invalid saved data.
    }

    function rememberDemo() {
        try {
            sessionStorage.setItem(storageKey, JSON.stringify(demo));
        } catch (_) {
            // The simulator also works without session storage.
        }
    }

    function authorized() {
        return !$("adminLayout").hidden &&
            currentUser?.role === "ADMIN";
    }

    function active() {
        return snapshot?.status === "RUNNING" ||
            snapshot?.status === "PAUSED";
    }

    function ready() {
        return !!demo && !demo.started && !active() &&
            snapshot?.matchId !== demo.matchId;
    }

    function feedback(message, error = false) {
        $("simFeedback").textContent = message;
        $("simFeedback").style.color = error ? "#b91c1c" : "#087f5b";
    }

    function acceptStatus(data) {
        snapshot = data;
        if (!statusKnown && $("simFeedback").textContent.startsWith("Unable to load status:")) {
            feedback("");
        }
        statusKnown = true;

        if (demo && data.matchId === demo.matchId && !demo.started) {
            demo.started = true;
            rememberDemo();
        }

        render();
    }

    function render() {
        const prepared = ready();
        const displayed = prepared ? null : snapshot;
        const matchId = prepared ? demo.matchId : displayed?.matchId;
        const status = !statusKnown ? "UNAVAILABLE"
            : prepared ? "READY"
                : displayed?.status || "IDLE";

        $("simStatus").textContent = status;
        $("simStatus").style.color =
            status === "RUNNING" || status === "READY" ||
            status === "COMPLETED" ? "#087f5b" :
                status === "FAILED" || status === "UNAVAILABLE"
                    ? "#b91c1c" : "#64748b";

        $("simMatchName").textContent =
            matchId && demo?.matchId === matchId
                ? demo.team1 + " vs " + demo.team2
                : matchId ? "Match #" + matchId : "No demo match selected";

        $("simMatchId").textContent = "Match ID: " + (matchId ?? "--");

        const legalBalls = displayed?.legalBalls ?? 0;
        $("simScore").textContent =
            (displayed?.runs ?? 0) + "/" + (displayed?.wickets ?? 0);

        $("simOvers").textContent =
            Math.floor(legalBalls / 6) + "." + (legalBalls % 6);

        $("simInnings").textContent =
            prepared ? "1" : displayed?.inningsNumber || "--";

        $("simDeliveries").textContent =
            displayed?.deliveriesGenerated ?? 0;

        $("simMessage").textContent =
            prepared ? "Demo created. Ready to start."
                : displayed?.message || "Waiting for simulation.";

        const locked = busy || !statusKnown || !authorized();

        $("simCreate").disabled = locked || active();
        $("simStart").disabled = locked || !prepared;
        $("simPause").disabled = locked || snapshot?.status !== "RUNNING";
        $("simResume").disabled = locked || snapshot?.status !== "PAUSED";
        $("simStop").disabled = locked || !active();
        $("simSpeed").disabled = locked || !prepared;
        $("simSeed").disabled = locked || !prepared;
        $("simRefresh").disabled = busy || polling;
    }

    async function refreshStatus() {
        if (busy || polling || section.hidden || !authorized()) return;

        polling = true;
        const version = revision;

        try {
            const data = await apiRequest("/admin/simulation/status");

            if (version !== revision) return;

            acceptStatus(data);

        } catch (error) {
            if (version !== revision) return;

            statusKnown = false;
            feedback("Unable to load status: " + error.message, true);

        } finally {
            polling = false;
            render();
        }
    }

    async function createDemo() {
        if (!authorized() || busy || active() || !statusKnown) return;

        if (ready() && !window.confirm(
            "Create another demo? The previous match will remain saved."
        )) return;

        busy = true;
        ++revision;
        feedback("Creating 22 players and a T20 match...");
        render();

        try {
            const data = await apiRequest("/admin/demo/create", {
                method: "POST"
            });

            demo = {
                matchId: Number(data.matchId),
                team1: data.team1,
                team2: data.team2,
                started: false
            };

            rememberDemo();
            feedback("Demo created successfully. Select Start.");

        } catch (error) {
            feedback("Creation failed: " + error.message, true);

        } finally {
            busy = false;
            render();
            refreshStatus();
        }
    }

    async function control(action) {
        if (!authorized() || busy || !statusKnown) return;

        let body;

        if (action === "start") {
            if (!ready()) return;

            const seedInput = $("simSeed").value.trim();
            const seed = seedInput === "" ? null : Number(seedInput);

            if (seed !== null &&
                (!Number.isInteger(seed) || seed < 0 || seed > 2147483647)) {
                feedback("Enter a whole-number seed from 0 to 2147483647.", true);
                return;
            }

            body = JSON.stringify({
                matchId: demo.matchId,
                intervalMillis: Number($("simSpeed").value),
                seed: seed
            });

        } else if (action === "pause") {
            if (snapshot?.status !== "RUNNING") return;

        } else if (action === "resume") {
            if (snapshot?.status !== "PAUSED") return;

        } else if (action === "stop") {
            if (!active()) return;
            if (!window.confirm("Stop simulation? Saved deliveries will remain.")) return;

        } else {
            return;
        }

        busy = true;
        ++revision;
        feedback("Processing " + action + "...");
        render();

        try {
            const options = { method: "POST" };
            if (body) options.body = body;

            const data = await apiRequest(
                "/admin/simulation/" + action, options
            );

            acceptStatus(data);
            feedback(data.message || "Action completed.");

        } catch (error) {
            feedback("Action failed: " + error.message, true);

        } finally {
            busy = false;
            render();
            refreshStatus();
        }
    }

    $("simCreate").addEventListener("click", createDemo);
    $("simRefresh").addEventListener("click", refreshStatus);
    $("simStart").addEventListener("click", () => control("start"));
    $("simPause").addEventListener("click", () => control("pause"));
    $("simResume").addEventListener("click", () => control("resume"));
    $("simStop").addEventListener("click", () => control("stop"));

    // Existing admin.js handles the section and active nav class.
    // This bubbling listener sets the new title and requests status.
    nav.addEventListener("click", event => {
        const button = event.target.closest('[data-section="simulation"]');
        if (!button) return;

        $("pageTitle").textContent = "Match Simulator";
        statusKnown = false;
        render();
        refreshStatus();
    });

    // No overlapping polling, no requests while another section is open.
    setInterval(refreshStatus, 1000);
    render();
})();