
"use strict";

(function () {

    function initializeVoiceAssistant() {

        const form = document.getElementById("askForm");
        const input = document.getElementById("questionInput");

        if (!form || !input) return;

        const container = document.createElement("div");

        container.style.cssText =
            "display:flex;flex-wrap:wrap;" +
            "align-items:center;gap:12px;margin-top:14px;";

        const button = document.createElement("button");

        button.type = "button";
        button.textContent = "🎙️ Ask by Voice";

        button.style.cssText =
            "background:#f3edff;color:#6d28d9;" +
            "border:1px solid #ddd0ff;border-radius:10px;" +
            "padding:11px 16px;font-weight:600;" +
            "cursor:pointer;font-size:14px;";

        const status = document.createElement("span");

        status.style.cssText =
            "font-size:13px;color:#64748b;";

        status.setAttribute("role", "status");
        status.setAttribute("aria-live", "polite");

        container.append(button, status);

        form.insertAdjacentElement("afterend", container);

        const SpeechRecognition =
            window.SpeechRecognition ||
            window.webkitSpeechRecognition;

        if (!SpeechRecognition) {
            button.disabled = true;
            status.textContent =
                "Voice recognition is unavailable in this browser.";
            return;
        }

        const recognition = new SpeechRecognition();

        recognition.lang = "en-IN";
        recognition.interimResults = false;
        recognition.continuous = false;
        recognition.maxAlternatives = 1;

        let listening = false;
        let selectedMatch = null;

        button.addEventListener("click", () => {

            if (listening) {
                recognition.stop();
                return;
            }

            selectedMatch =
                typeof state !== "undefined"
                    ? state.matchId
                    : null;

            if (selectedMatch === null) {
                status.textContent =
                    "Select a match first.";
                return;
            }

            try {
                recognition.start();
            } catch (error) {
                status.textContent = error.message;
            }
        });

        recognition.onstart = () => {
            listening = true;
            button.textContent = "🔴 Stop Listening";
            status.textContent = "Listening... Speak your question.";
        };

        recognition.onresult = event => {

            if (typeof state !== "undefined" &&
                state.matchId !== selectedMatch) {

                status.textContent =
                    "Match changed. Please ask again.";
                return;
            }

            const question =
                event.results[0][0].transcript.trim();

            if (!question) {
                status.textContent = "No question detected.";
                return;
            }

            input.value = question;

            status.textContent = "Question recognized.";

            form.requestSubmit();
        };

        recognition.onerror = event => {
            status.textContent =
                "Voice unavailable: " + event.error +
                ". You can still type your question.";
        };

        recognition.onend = () => {
            listening = false;
            button.textContent = "🎙️ Ask by Voice";

            if (status.textContent.startsWith("Listening")) {
                status.textContent = "Tap to speak again.";
            }
        };
    }

    if (document.readyState === "loading") {
        document.addEventListener(
            "DOMContentLoaded",
            initializeVoiceAssistant
        );
    } else {
        initializeVoiceAssistant();
    }

})();
