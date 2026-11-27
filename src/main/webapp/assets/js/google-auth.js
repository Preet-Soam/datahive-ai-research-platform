(() => {
    const form = document.querySelector("[data-google-auth]");
    if (!form) return;
    const slot = form.querySelector("[data-google-button]");
    const status = form.querySelector("[data-google-status]");
    const clientId = form.dataset.googleClientId;
    let attempts = 0;
    let submitted = false;
    if (!slot || !clientId) return;
    const showLoadFailure = () => {
        if (!status) return;
        status.hidden = false;
        status.replaceChildren(document.createTextNode("Google sign-in could not load. Your email and password option is still available. "));
        const retry = document.createElement("a");
        retry.href = window.location.href;
        retry.textContent = "Reload to try again";
        status.append(retry);
    };
    const retry = () => {
        if (!window.google?.accounts?.id) {
            if (++attempts < 60) window.setTimeout(retry, 120);
            else showLoadFailure();
            return;
        }
        window.google.accounts.id.initialize({
            client_id: clientId,
            nonce: form.dataset.googleNonce,
            auto_select: false,
            callback: response => {
                if (submitted) return;
                const credential = form.querySelector("input[name='credential']");
                if (!response?.credential || !credential) {
                    if (status) {
                        status.hidden = false;
                        status.textContent = "Google did not return a sign-in credential. Please try again.";
                    }
                    return;
                }
                credential.value = response.credential;
                if (form.dataset.googleMode === "register") {
                    const source = document.querySelector(form.dataset.roleSource);
                    form.querySelector("input[name='role']").value = source?.querySelector("input[name='role']:checked")?.value || "RESEARCHER";
                    form.querySelector("input[name='adminInviteCode']").value = source?.querySelector("input[name='adminInviteCode']")?.value || "";
                }
                submitted = true;
                form.setAttribute("aria-busy", "true");
                if (status) {
                    status.hidden = false;
                    status.textContent = "Verifying your Google account securely...";
                }
                form.requestSubmit();
            }
        });
        window.google.accounts.id.renderButton(slot, {
            type: "standard",
            theme: "outline",
            size: "large",
            text: form.dataset.googleMode === "register" ? "signup_with" :
                form.dataset.googleMode === "continue" ? "continue_with" : "signin_with",
            shape: "rectangular",
            logo_alignment: "left",
            width: Math.min(400, Math.max(200, Math.round(slot.getBoundingClientRect().width)))
        });
    };
    retry();
})();
