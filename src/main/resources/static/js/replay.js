// KRIKBUZZ LIVE - COMPLETED MATCH REPLAY
(() => {
    "use strict";

    const $ = id => document.getElementById(id);
    const scorecard = $("scorecard");
    if (!scorecard || $("matchReplay")) return;

    scorecard.insertAdjacentHTML("beforebegin", `
        <article id="matchReplay" class="panel" hidden>
            <div class="panel-heading">
                <h3>Match Replay</h3>
                <span id="replayStatus">Ready to load</span>
            </div>

            <p>Watch the recorded deliveries of this completed match.</p>

            <button id="replayLoad" type="button"
                    class="btn btn-primary" style="margin:12px 0;">
                Load Replay
            </button>

            <p id="replayNotice" role="status" aria-live="polite"></p>

            <div id="replayControls" hidden>

                <div class="team-score" style="margin:14px 0;">
                    <div>
                        <h3 id="replayTeam">--</h3>
                        <div id="replayScore" class="score-value">0/0</div>
                        <p>Innings <span id="replayInnings">1</span> ·
                            Overs <span id="replayOvers">0.0</span>
                        </p>
                        <p id="replayTarget"></p>
                    </div>
                    <div class="run-rate">
                        <span>Run rate</span>
                        <strong id="replayRate">0.00</strong>
                    </div>
                </div>

                <div class="recent-deliveries">
                    <h4>Recent replayed deliveries</h4>
                    <div id="replayBalls" class="ball-list"></div>
                </div>

                <div style="margin:14px 0; padding:14px;
                            border-left:3px solid #087f5b;
                            border-radius:6px; background:#e7f5f0;">
                    <strong id="replayBallPosition">Match start</strong>
                    <p id="replayCommentary">Waiting for first delivery.</p>
                </div>

                <label for="replayTimeline">Replay timeline</label>
                <input type="range" id="replayTimeline"
                       min="0" max="0" value="0" step="1"
                       style="width:100%; accent-color:#087f5b;">
                <p id="replayProgress">0 / 0 deliveries</p>

                <div style="display:flex; flex-wrap:wrap; gap:8px;
                            margin:14px 0;">
                    <button id="replayRestart" type="button"
                            class="btn btn-outline">↺ Restart</button>

                    <button id="replayPrevious" type="button"
                            class="btn btn-outline">Previous</button>

                    <button id="replayPlay" type="button"
                            class="btn btn-primary">▶ Play</button>

                    <button id="replayNext" type="button"
                            class="btn btn-outline">Next</button>
                </div>

                <label for="replaySpeed">Playback speed</label>
                <select id="replaySpeed"
                        style="padding:8px; border:1px solid #cbd5e1;
                               border-radius:6px; margin:6px;">
                    <option value="2000">0.5x</option>
                    <option value="1000" selected>1x</option>
                    <option value="500">2x</option>
                    <option value="250">4x</option>
                </select>

                <p id="replayResult" class="match-result" hidden></p>

                <p style="color:#64748b; margin-top:12px;">
                    Replay only — does not change the original match.
                </p>
            </div>
        </article>
    `);

    const panel = $("matchReplay");
    let matchId = null;
    let version = 0;
    let frames = [];
    let position = 0;
    let timer = null;
    let playing = false;
    let loading = false;
    let finalResult = "";

    function selectedCompletedMatch() {
        return state.liveScore?.status === "COMPLETED"
            ? state.matchId : null;
    }

    function syncSelection() {
        const selected = selectedCompletedMatch();

        if (selected !== matchId) {
            pause();
            ++version;
            matchId = selected;
            frames = [];
            position = 0;
            loading = false;
            finalResult = "";

            $("replayLoad").hidden = false;
            $("replayLoad").disabled = false;
            $("replayControls").hidden = true;
            $("replayNotice").textContent = "";
            $("replayStatus").textContent = "Ready to load";
        }

        panel.hidden = selected === null;
    }

    function number(value) {
        const n = Number(value ?? 0);
        if (!Number.isSafeInteger(n) || n < 0) {
            throw new Error("Invalid recorded score");
        }
        return n;
    }

    // Rebuild the scoreboard from recorded deliveries in ID order.
    function buildFrames(innings, histories, format) {
        const result = [];
        let inconsistent = false;
        let firstRuns = 0;

        innings.forEach((item, index) => {
            let runs = 0;
            let wickets = 0;
            let legalBalls = 0;
            let extras = 0;

            const team = item.battingTeam?.name || "Batting team";
            const inningsNumber = Number(item.inningsNumber);

            const target = index === 1 && ["T20", "ODI"].includes(format)
                ? firstRuns + 1 : null;

            if (index === 0) {
                result.push({
                    team, inningsNumber, runs, wickets,
                    legalBalls, extras, target, ball: null
                });
            }

            const balls = [...histories[index]].sort(
                (a, b) => a.id - b.id
            );

            for (const ball of balls) {
                const extraType = String(
                    ball.extraType || "NONE"
                ).toUpperCase();

                runs += number(ball.runs) + number(ball.extraRuns);

                extras += number(ball.extraRuns);

                if (ball.wicket === true) wickets++;

                if (extraType !== "WIDE" &&
                    extraType !== "NO_BALL") {

                    legalBalls++;
                }

                result.push({
                    team, inningsNumber, runs, wickets,
                    legalBalls, extras, target, ball
                });
            }

            if (index === 0) {
                firstRuns = number(item.totalRuns);
            }

            // Detect legacy matches with missing delivery records.
            if (runs !== Number(item.totalRuns) ||
                wickets !== Number(item.totalWickets) ||
                legalBalls !== Number(item.legalBalls) ||
                extras !== Number(item.extras)) {

                inconsistent = true;
            }
        });

        return {
            frames: result,
            inconsistent
        };
    }

    async function loadReplay() {
        syncSelection();

        if (loading || matchId === null) return;

        pause();

        loading = true;

        const request = ++version;
        const requestedMatch = matchId;

        const format = String(
            state.liveScore.matchFormat || ""
        ).toUpperCase();

        finalResult = $("matchResult").textContent.trim();

        $("replayLoad").disabled = true;
        $("replayStatus").textContent = "Loading";

        $("replayNotice").textContent =
            "Loading recorded deliveries...";

        try {
            const data = await api(
                `/innings/match/${requestedMatch}`
            );

            if (request !== version ||
                selectedCompletedMatch() !== requestedMatch) return;

            if (!Array.isArray(data) || !data.length) {
                throw new Error("No innings available for replay.");
            }

            const innings = [...data].sort(
                (a, b) => a.inningsNumber - b.inningsNumber
            );

            const histories = await Promise.all(
                innings.map(item =>
                    api(`/balls/innings/${item.id}`)
                )
            );

            if (request !== version ||
                selectedCompletedMatch() !== requestedMatch) return;

            if (histories.some(list => !Array.isArray(list))) {

                throw new Error(
                    "Unable to read the recorded deliveries."
                );
            }

            const replay = buildFrames(
                innings,
                histories,
                format
            );

            if (replay.frames.length < 2) {

                throw new Error(
                    "No deliveries available for replay."
                );
            }

            frames = replay.frames;
            position = 0;

            $("replayLoad").hidden = true;
            $("replayControls").hidden = false;
            $("replayTimeline").max = frames.length - 1;

            $("replayNotice").textContent = replay.inconsistent
                ? "Some saved innings totals differ from the recorded balls. Replay shows recorded deliveries only."
                : "";

            render();

        } catch (error) {

            if (request !== version) return;

            $("replayStatus").textContent = "Unavailable";
            $("replayNotice").textContent = error.message;

        } finally {

            if (request === version) {

                loading = false;
                $("replayLoad").disabled = false;
            }
        }
    }

    function render() {

        if (!frames.length) return;

        const frame = frames[position];
        const ball = frame.ball;
        const last = frames.length - 1;

        $("replayTeam").textContent = frame.team;

        $("replayScore").textContent =
            frame.runs + "/" + frame.wickets;

        $("replayInnings").textContent =
            frame.inningsNumber;

        $("replayOvers").textContent =
            Math.floor(frame.legalBalls / 6) +
            "." +
            (frame.legalBalls % 6);

        $("replayRate").textContent =
            frame.legalBalls === 0
                ? "0.00"
                : (frame.runs * 6 / frame.legalBalls).toFixed(2);

        $("replayTarget").textContent =
            frame.target === null ? ""
                : "Target: " + frame.target +
                " · Runs needed: " +
                Math.max(0, frame.target - frame.runs);

        $("replayBallPosition").textContent = ball
            ? "Ball " + ball.overNumber + "." + ball.ballNumber
            : "Match start";

        $("replayCommentary").textContent = ball
            ? ball.commentary ||
            ((ball.bowler?.name || "Bowler") + " to " +
                (ball.batsman?.name || "Batter"))
            : "Waiting for first delivery.";

        $("replayBalls").replaceChildren();

        frames.slice(
            Math.max(1, position - 5),
            position + 1
        )
            .filter(item =>
                item.inningsNumber === frame.inningsNumber
            )
            .forEach(item => {

                const delivery = item.ball;
                const chip = document.createElement("span");

                chip.className =
                    "ball ball-chip " + ballClass(delivery);

                chip.textContent = ballDisplay(delivery);

                chip.title = delivery.commentary || "";

                $("replayBalls").appendChild(chip);
            });

        $("replayProgress").textContent =
            position + " / " + last + " deliveries";

        $("replayTimeline").value = position;

        $("replayPrevious").disabled = position === 0;

        $("replayNext").disabled = position === last;

        $("replayPlay").textContent =
            playing ? "Ⅱ Pause" : "▶ Play";

        $("replayStatus").textContent =
            playing ? "Playing" :
                position === last ? "Finished" :
                    position === 0 ? "Ready" : "Paused";

        $("replayResult").hidden =
            position !== last || !finalResult;

        $("replayResult").textContent = finalResult;
    }

    function pause() {

        clearTimeout(timer);

        timer = null;

        playing = false;
    }

    function schedule() {

        clearTimeout(timer);

        if (!playing) return;

        timer = setTimeout(() => {

            if (!playing ||
                matchId !== selectedCompletedMatch()) {

                pause();

                syncSelection();

                return;
            }

            position = Math.min(
                position + 1,
                frames.length - 1
            );

            if (position === frames.length - 1) {

                pause();
            }

            render();

            schedule();

        }, Number($("replaySpeed").value));
    }

    $("replayLoad").addEventListener(
        "click",
        loadReplay
    );

    $("replayPlay").addEventListener("click", () => {

        if (!frames.length) return;

        if (playing) {

            pause();

        } else {

            if (position === frames.length - 1) {

                position = 0;
            }

            playing = true;

            schedule();
        }

        render();
    });

    function seek(next) {

        if (!frames.length) return;

        pause();

        position = Math.max(
            0,
            Math.min(next, frames.length - 1)
        );

        render();
    }

    $("replayRestart").addEventListener(
        "click",
        () => seek(0)
    );

    $("replayPrevious").addEventListener(
        "click",
        () => seek(position - 1)
    );

    $("replayNext").addEventListener(
        "click",
        () => seek(position + 1)
    );

    $("replayTimeline").addEventListener(
        "input",
        event => seek(Number(event.target.value))
    );

    $("replaySpeed").addEventListener(
        "change",
        schedule
    );

    // Handle match changes and live-to-completed transitions.
    const observer = new MutationObserver(syncSelection);

    observer.observe($("matchStatus"), {
        childList: true,
        subtree: true,
        characterData: true
    });

    syncSelection();

})();