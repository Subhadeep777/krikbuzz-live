"use strict";

(function () {

    const STORAGE_KEY = "krikbuzz_offline_scorecard";
    let lastSaved = "";
    let status;

    function teamName(team) {
        return typeof team === "string"
            ? team
            : team?.name || "-";
    }

    function saveScorecard() {

        if (typeof state === "undefined") return;

        const score = state.liveScore;

        if (!score || !Array.isArray(score.innings)) return;

        const snapshot = {
            matchId: score.matchId ?? state.matchId,
            title:
                teamName(score.team1) +
                " vs " +
                teamName(score.team2),
            status: score.status,
            venue: score.venue,
            result: score.result || score.matchResult || "",
            innings: score.innings.map(item => ({
                number: item.inningsNumber,
                team: teamName(item.battingTeam),
                score: item.score ??
                    `${item.totalRuns ?? 0}/${item.totalWickets ?? 0}`,
                overs: item.overs,
                extras: item.extras,
                batting: (item.batting || []).map(p => ({
                    player: p.playerName,
                    runs: p.runs,
                    balls: p.balls,
                    fours: p.fours,
                    sixes: p.sixes,
                    strikeRate: p.strikeRate,
                    dismissal: p.dismissal ||
                        (p.out ? "Out" : "Not out")
                })),
                bowling: (item.bowling || []).map(p => ({
                    player: p.playerName,
                    overs: p.overs,
                    maidens: p.maidens,
                    runs: p.runs,
                    wickets: p.wickets,
                    economy: p.economy
                }))
            }))
        };

        const serialized = JSON.stringify(snapshot);

        if (serialized === lastSaved) return;

        try {
            localStorage.setItem(
                STORAGE_KEY,
                JSON.stringify({
                    ...snapshot,
                    savedAt: new Date().toISOString()
                })
            );

            lastSaved = serialized;

            if (status) {
                status.textContent =
                    "Scorecard saved on this device.";
            }
        } catch (error) {
            console.warn("Offline storage unavailable", error);
        }
    }

    function initialize() {

        const tabs =
            document.getElementById("inningsTabs");

        if (tabs) {

            const actions = document.createElement("div");

            actions.style.cssText =
                "display:flex;flex-wrap:wrap;gap:12px;" +
                "align-items:center;margin:14px 0;";

            const link = document.createElement("a");

            link.href = "/offline-scorecard.html";
            link.textContent = "View Saved Scorecard";

            link.style.cssText =
                "background:#e4f4ed;color:#065f46;" +
                "border-radius:8px;padding:10px 14px;" +
                "font-weight:600;text-decoration:none;";

            status = document.createElement("span");

            status.setAttribute("role", "status");
            status.style.cssText =
                "color:#64748b;font-size:13px;";

            actions.append(link, status);

            tabs.insertAdjacentElement("afterend", actions);
        }

        saveScorecard();

        setInterval(saveScorecard, 1000);

        window.addEventListener("pagehide", saveScorecard);

        if ("serviceWorker" in navigator) {
            navigator.serviceWorker.register("/sw.js")
                .then(registration => {
                    console.log("PWA registered", registration.scope);
                })
                .catch(error => {
                    console.error("PWA registration failed", error);
                });
        }
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", initialize);
    } else {
        initialize();
    }

})();