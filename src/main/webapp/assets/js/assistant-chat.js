(() => {
    // A local retrieval assistant: rank the user's meaning against concise, verified product guidance.
    // It intentionally makes no external requests and keeps only short-lived context in this widget.
    const knowledge = [
        { id: "feedback", title: "Feedback and improvement ideas", terms: ["feedback", "improvement", "feature idea", "suggestion", "make better", "request a feature", "something is missing"], answer: "Feedback and improvement ideas share one support category. Open Contact, choose that category, describe the change you want, and submit it. DataHive gives the request a reference number for follow-up.", links: [{ label: "Share an idea", path: "/contact" }, { label: "Open the Help desk", path: "/help" }], followups: ["How do I contact support?", "What happens after I send feedback?"] },
        { id: "support", title: "Contact and help desk", terms: ["contact", "support", "help desk", "ticket", "reference number", "report a problem", "error", "something failed"], answer: "Use the Help desk for setup instructions and common fixes, or Contact to send a trackable request. Include the page, what you expected, and the exact error. Never include passwords, access tokens, or private dataset contents.", links: [{ label: "Open Help desk", path: "/help" }, { label: "Contact support", path: "/contact" }], followups: ["How do support tickets work?", "I have a setup error"] },
        { id: "research", title: "Start a research project", terms: ["start research", "researcher", "research workflow", "where do i start", "first project", "study", "research question"], answer: "A useful workflow is: create a project with a clear research question, upload and profile a dataset, inspect its schema, configure a model test, review held-out results, then share the project with collaborators. Start with a small baseline so you have a result to compare against.", links: [{ label: "Research overview", path: "/research" }, { label: "Create a project", path: "/projects?open=1" }, { label: "Open Data Model Lab", path: "/model-lab" }], followups: ["How should I prepare a dataset?", "How do I invite a collaborator?"] },
        { id: "projects", title: "Projects and research workspaces", terms: ["project", "projects", "workspace", "create project", "research question", "owner", "archive project"], answer: "Projects keep a study's purpose, owner, team, datasets, and experiments together. Create or open one from Projects. Give it a descriptive title and research question; add collaborators from the Collaboration page. Access is scoped to project membership.", links: [{ label: "Open Projects", path: "/projects" }, { label: "Manage collaborators", path: "/collaboration" }], followups: ["How do I upload data to a project?", "How can I share a project?"] },
        { id: "formats", title: "Upload and detect dataset formats", terms: ["dataset", "upload", "file format", "csv", "tsv", "json", "json lines", "jsonl", "excel", "xlsx", "xls", "spreadsheet", "detect format"], answer: "Open Datasets, choose a project, and upload a CSV, TSV, JSON, JSON Lines, XLS, or XLSX table. DataHive detects the format and normalizes supported tabular files for profiling. Include a header row. JSON should contain objects, and JSON Lines should have one object per line.", links: [{ label: "Upload a dataset", path: "/datasets" }, { label: "Data format help", path: "/help#datasets" }], followups: ["What columns can a model use?", "How do I inspect missing values?"] },
        { id: "profiles", title: "Dataset profiles and data quality", terms: ["missing values", "data profile", "column types", "profile data", "columns", "data quality", "distinct values", "sample values", "numeric columns"], answer: "Open a dataset profile to inspect detected format, inferred column types, missing-value counts, distinct values, and sample values. Data Model Lab previews normalized rows. Current classifiers use numeric input columns; categorical values can be labels, but categorical feature encoding is not currently available.", links: [{ label: "Open Datasets", path: "/datasets" }, { label: "Inspect in Data Model Lab", path: "/model-lab" }], followups: ["How do I choose a target?", "Which model types are supported?"] },
        { id: "lab", title: "Data Model Lab and test environment", terms: ["model lab", "preview rows", "test environment", "sandbox", "model inputs", "configure", "test my data", "prepare a run"], answer: "Data Model Lab is the single place to prepare a model run. Select a project dataset, inspect its schema and sample rows, choose the target and numeric input columns, choose CPU or an available OpenCL GPU, then start the test. The run is saved and evaluated on rows held out from fitting.", links: [{ label: "Open Data Model Lab", path: "/model-lab" }, { label: "Review saved experiments", path: "/experiments" }], followups: ["How are model results evaluated?", "How do I choose CPU or GPU?"] },
        { id: "testing", title: "Test a model and inspect test cases", terms: ["test trained model", "test model", "test a model", "model testing", "test cases", "prediction", "evaluate model", "new data", "holdout"], answer: "To evaluate a model, open Data Model Lab, choose the target and numeric features, and start a run. DataHive uses a deterministic stratified 80/20 split: training rows fit the model, and held-out rows measure performance. In the completed run, Test case explorer shows actual and predicted labels, whether each prediction matched, and confidence for a sample of held-out cases.", links: [{ label: "Start a model test", path: "/model-lab" }, { label: "Open test results", path: "/experiments" }], followups: ["What does confidence mean?", "How do I compare two runs?"] },
        { id: "models", title: "Train models and choose an algorithm", terms: ["train", "training", "train model", "start model", "algorithm", "experiment", "epochs", "learning rate", "logistic regression", "decision tree", "classification"], answer: "DataHive currently supports logistic regression for two-class classification and a depth-limited decision tree for two to twenty classes. Choose a target and numeric inputs in Data Model Lab. The split is reproducible, and each run stores its settings, metrics, progress log, and held-out prediction sample.", links: [{ label: "Configure a model", path: "/model-lab" }, { label: "Review experiments", path: "/experiments" }], followups: ["How many model parameters are used?", "Can I train on a GPU?"] },
        { id: "compute", title: "CPU and GPU training", terms: ["gpu", "graphics card", "opencl", "gpu training", "cpu", "processor", "hardware", "local training", "nvidia", "amd", "accelerator"], answer: "DataHive automatically detects processor cores, host CPU load, system RAM and its use, DataHive JVM heap use, and compatible OpenCL GPUs. GPU training is available for logistic regression when the driver exposes an OpenCL device; decision trees run on CPU. The hardware panel appears in Data Model Lab and Admin AI operations. Select the backend in the model setup based on the detected device and workload.", links: [{ label: "See local hardware", path: "/model-lab" }, { label: "Open Admin AI operations", path: "/admin?tab=operations" }], followups: ["How much RAM is DataHive using?", "Why is my GPU not detected?"] },
        { id: "efficiency", title: "Resource use, efficiency, and model parameters", terms: ["ram", "memory usage", "cpu usage", "system specs", "hardware usage", "efficiency", "model parameters", "parameter count", "model size", "rows per second", "throughput", "billion parameters"], answer: "The live hardware panel reports CPU load, processor cores, total and used system RAM, detected GPU and driver-reported GPU memory, plus DataHive JVM heap use. Completed runs show end-to-end rows per second and model footprint. Logistic regression has one learned weight per selected feature plus a bias. A decision tree count includes split thresholds and leaf class scores. These compact tabular models are measured in parameters, not billions. GPU utilization is shown only when a local driver exposes it.", links: [{ label: "Open Data Model Lab", path: "/model-lab" }, { label: "Review a run footprint", path: "/experiments" }], followups: ["How is a model tested?", "Can I compare run speed?"] },
        { id: "metrics", title: "Accuracy, confusion matrix, and evaluation", terms: ["confusion matrix", "accuracy", "precision", "recall", "f1", "holdout", "test split", "run results", "confidence", "false positive", "false negative"], answer: "Open a completed run in Experiments. Accuracy, precision, recall, and F1 are calculated from held-out data. The confusion matrix compares actual and predicted labels; per-class scores show where performance differs by class. Test case explorer gives a row-level sample. Treat metrics from small datasets as an early signal, not proof of generalization.", links: [{ label: "View Experiments", path: "/experiments" }, { label: "Evaluation guide", path: "/help#experiments" }], followups: ["How do I compare experiments?", "What does a confusion matrix mean?"] },
        { id: "reproducibility", title: "Compare and reproduce experiments", terms: ["compare runs", "compare experiments", "reproducibility", "manifest", "download report", "export results", "same seed", "repeat a run"], answer: "In Experiments, select two to four completed runs to compare. A run detail also provides a CSV report and a JSON reproducibility manifest with model settings, selected features, seed, split, metrics, and logs. Matching dataset and target choices makes comparisons more meaningful.", links: [{ label: "Compare experiments", path: "/experiments" }, { label: "Reproducibility help", path: "/help#experiments" }], followups: ["Where are individual test cases?", "How do I start another run?"] },
        { id: "collaboration", title: "Invite a collaborator", terms: ["collaborator", "team", "invite", "membership", "share project", "access project", "teammate"], answer: "Collaboration is scoped to a project. Open Collaboration, choose the project, and add an active researcher by email. Members can access that project's datasets and experiment history. Ask an administrator to activate an account if the person is not available to invite.", links: [{ label: "Manage collaboration", path: "/collaboration" }, { label: "Open Projects", path: "/projects" }], followups: ["Who can see my data?", "How do I create a project?"] },
        { id: "admin", title: "Administrator tools", terms: ["admin", "administrator", "users and access", "admin features", "manage users", "support queue", "usage reports", "activity log", "platform operations"], answer: "Administrators manage accounts and roles, project owners and lifecycle, compute and storage records, AI run status and logs, usage reports, activity history, and help-desk requests. Researchers configure and own model training runs. Open AI operations for live local hardware and run oversight.", links: [{ label: "Admin overview", path: "/admin?tab=overview" }, { label: "AI operations", path: "/admin?tab=operations" }, { label: "Support desk", path: "/admin?tab=support" }], followups: ["How do I review a help ticket?", "Where can I see hardware use?"] },
        { id: "account", title: "Sign in and account access", terms: ["login", "sign in", "password", "account", "register", "google sign in", "google login", "expired form", "400 bad request"], answer: "Use Sign in for an existing account or Create account to register. Google sign-in appears only when OAuth is configured for this local installation. If a sign-in form expires, reload it and submit the refreshed form. Account recovery options depend on the local installation settings.", links: [{ label: "Sign in", path: "/login" }, { label: "Create account", path: "/register" }, { label: "Help desk", path: "/help#accounts" }], followups: ["Why is the sign-in form expiring?", "How do Google sign-in settings work?"] },
        { id: "profile", title: "Profile and preferences", terms: ["profile", "change name", "account settings", "change password", "avatar", "preferences"], answer: "Open Profile from your signed-in workspace to update account details and preferences. For account access problems, send a Help desk request and include the page and error text, but never share a password.", links: [{ label: "Open Profile", path: "/profile" }, { label: "Help desk", path: "/help" }], followups: ["How do I contact support?", "How do I sign out?"] },
        { id: "privacy", title: "Privacy and local data", terms: ["data privacy", "where is data stored", "external", "hugging face", "cloud", "local first", "send data", "private dataset"], answer: "DataHive is configured as a local-first workspace. Dataset uploads and CPU/GPU training use this application's local storage. This assistant searches a built-in guide in your browser and does not send questions to an external AI service. Access to research data is scoped to project members. Do not put private data in support messages.", links: [{ label: "Privacy and workflow", path: "/home#platform" }, { label: "Contact", path: "/contact" }], followups: ["Who can access a project?", "What does the assistant use to answer?"] },
        { id: "website", title: "DataHive website and navigation", terms: ["website", "home page", "navigation", "what is datahive", "about datahive", "features", "where is", "how do i find"], answer: "DataHive connects research projects, data profiling, local model testing, evaluation, reproducibility, collaboration, and support. Public pages explain the platform; after sign-in, the workspace sidebar links to research tools. The Home link returns to the website without signing you out.", links: [{ label: "DataHive Home", path: "/home" }, { label: "Research overview", path: "/research" }, { label: "Full help desk", path: "/help" }], followups: ["How do I begin a study?", "Where do I upload data?"] },
        { id: "setup", title: "Local setup and installation", terms: ["install", "setup", "tomcat", "maven", "run locally", "localhost", "404", "start server", "build failed"], answer: "Use the project README for Java, Maven, and Tomcat requirements and local run steps. If setup fails, note the exact script or command, the step you ran, and the full error, then submit it through Contact under Feedback and improvement ideas. A 404 at /datahive usually means the webapp has not deployed under that context path.", links: [{ label: "Setup guide", path: "/help#setup" }, { label: "Contact support", path: "/contact" }], followups: ["What should I include in a setup ticket?", "How do I open the local site?"] }
    ];

    const stopWords = new Set("a an and are as at be can could did do does for from how i in is it me my of on or our please should so that the their them then there these this to use was we what when where which who why with would you your".split(" "));
    const synonymGroups = [
        ["gpu", "graphics", "graphics card", "accelerator", "opencl", "nvidia", "amd"],
        ["cpu", "processor", "cores", "central processing unit"],
        ["ram", "memory", "system memory", "heap"],
        ["upload", "import", "add data", "dataset"],
        ["model lab", "sandbox", "test environment", "model testing"],
        ["help desk", "support", "contact", "ticket", "issue", "problem"],
        ["feedback", "suggestion", "improvement", "feature idea"],
        ["result", "metrics", "evaluation", "score", "performance"],
        ["project", "workspace", "study", "research"],
        ["sign in", "login", "authentication", "account access"]
    ];
    const normalize = value => value.toLocaleLowerCase().normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
    const tokenize = value => normalize(value).split(" ").filter(token => token.length > 1 && !stopWords.has(token));
    const withinOneTypo = (left, right) => {
        if (Math.abs(left.length - right.length) > 1 || Math.min(left.length, right.length) < 5) return false;
        let previous = Array.from({ length: right.length + 1 }, (_, index) => index);
        for (let i = 1; i <= left.length; i++) {
            const current = [i];
            let rowMinimum = i;
            for (let j = 1; j <= right.length; j++) {
                current[j] = Math.min(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + (left[i - 1] === right[j - 1] ? 0 : 1));
                rowMinimum = Math.min(rowMinimum, current[j]);
            }
            if (rowMinimum > 1) return false;
            previous = current;
        }
        return previous[right.length] <= 1;
    };
    const expandQuery = tokens => {
        const expanded = new Set(tokens);
        const normalized = ` ${tokens.join(" ")} `;
        synonymGroups.forEach(group => {
            if (group.some(term => normalized.includes(` ${normalize(term)} `))) {
                group.forEach(term => tokenize(term).forEach(token => expanded.add(token)));
            }
        });
        return expanded;
    };

    function rankKnowledge(question, contextualIds = []) {
        const query = normalize(question);
        const originalTokens = tokenize(question);
        const queryTokens = expandQuery(originalTokens);
        const contextualTokens = new Set(contextualIds.flatMap(id => {
            const card = knowledge.find(item => item.id === id);
            return card ? tokenize(`${card.title} ${card.terms.join(" ")}`).slice(0, 8) : [];
        }));
        const followup = /^(and|also|what about|how about|why|where|which|can it|does it|is it)\b/.test(query) || originalTokens.length <= 3;
        if (followup) contextualTokens.forEach(token => queryTokens.add(token));
        const scored = knowledge.map(item => {
            const aliases = item.terms.map(normalize);
            const titleTokens = new Set(tokenize(item.title));
            const termTokens = new Set(item.terms.flatMap(tokenize));
            const bodyTokens = new Set(tokenize(item.answer));
            let score = 0;
            let directHits = 0;
            originalTokens.forEach(token => {
                if (termTokens.has(token)) { score += 2.8; directHits++; }
                else if (titleTokens.has(token)) { score += 2.4; directHits++; }
                else if ([...termTokens, ...titleTokens].some(candidate => withinOneTypo(token, candidate))) { score += 1.7; directHits++; }
                else if (bodyTokens.has(token)) score += 0.45;
            });
            queryTokens.forEach(token => {
                if (!originalTokens.includes(token) && (termTokens.has(token) || titleTokens.has(token))) score += 0.7;
            });
            aliases.forEach(alias => {
                if (alias.length > 2 && query.includes(alias)) score += alias.includes(" ") ? 4.8 : 2.2;
            });
            if (contextualIds.includes(item.id)) score += followup ? 0.55 : 0;
            const coverage = originalTokens.length ? directHits / originalTokens.length : 0;
            return { item, score, coverage };
        }).sort((a, b) => b.score - a.score);
        if (!scored.length || scored[0].score < 2.6 || scored[0].coverage < 0.18 && scored[0].score < 4.8) return { matches: [], followup };
        const best = scored[0].score;
        const matches = scored.filter((result, index) => index === 0 || (result.score >= Math.max(3.2, best * 0.48) && result.coverage >= 0.24)).slice(0, 3);
        return { matches: matches.map(result => result.item), followup };
    }

    document.addEventListener("DOMContentLoaded", () => {
        document.querySelectorAll("[data-site-assistant]").forEach(widget => {
            const context = widget.dataset.contextRoot || "";
            const launch = widget.querySelector("[data-assistant-open]");
            const panel = widget.querySelector("[data-assistant-panel]");
            const close = widget.querySelector("[data-assistant-close]");
            const messages = widget.querySelector("[data-assistant-messages]");
            const form = widget.querySelector("[data-assistant-form]");
            const input = form?.querySelector("input[name=question]");
            if (!launch || !panel || !messages || !form || !input) return;
            let recentTopics = [];
            let busy = false;

            const setOpen = open => {
                panel.hidden = !open;
                launch.setAttribute("aria-expanded", String(open));
                if (open) input.focus(); else launch.focus();
            };
            launch.addEventListener("click", () => setOpen(panel.hidden));
            close?.addEventListener("click", () => setOpen(false));
            document.addEventListener("keydown", event => {
                if (event.key === "Escape" && !panel.hidden) setOpen(false);
            });

            const scrollToLatest = () => { messages.scrollTop = messages.scrollHeight; };
            const clearFollowups = () => messages.querySelector("[data-assistant-followups]")?.remove();
            const addMessage = (text, sender, links = [], title = "") => {
                const article = document.createElement("article");
                article.className = `assistant-message assistant-message-${sender}`;
                if (title) {
                    const heading = document.createElement("strong");
                    heading.className = "assistant-answer-title";
                    heading.textContent = title;
                    article.append(heading);
                }
                const paragraph = document.createElement("p");
                paragraph.textContent = text;
                article.append(paragraph);
                if (links.length) {
                    const actions = document.createElement("div");
                    actions.className = "assistant-message-links";
                    links.forEach(link => {
                        const anchor = document.createElement("a");
                        anchor.href = `${context}${link.path}`;
                        anchor.textContent = link.label;
                        actions.append(anchor);
                    });
                    article.append(actions);
                }
                messages.append(article);
                scrollToLatest();
                return article;
            };
            const addFollowups = items => {
                const prompts = [...new Set(items.flatMap(item => item.followups || []))].slice(0, 3);
                if (!prompts.length) return;
                const group = document.createElement("div");
                group.className = "assistant-suggestions assistant-followups";
                group.dataset.assistantFollowups = "true";
                prompts.forEach(prompt => {
                    const button = document.createElement("button");
                    button.type = "button";
                    button.dataset.assistantPrompt = prompt;
                    button.textContent = prompt;
                    group.append(button);
                });
                messages.append(group);
                scrollToLatest();
            };
            const showTyping = () => {
                const typing = document.createElement("div");
                typing.className = "assistant-typing";
                typing.dataset.assistantTyping = "true";
                typing.setAttribute("aria-label", "DataHive is preparing an answer");
                typing.innerHTML = "<i></i><i></i><i></i>";
                messages.append(typing);
                scrollToLatest();
            };
            const setBusy = value => {
                busy = value;
                form.querySelector("button[type=submit]").disabled = value;
                input.disabled = value;
            };
            const isGreeting = text => /^(hi|hello|hey|good morning|good afternoon|good evening)\b/.test(normalize(text));
            const isThanks = text => /^(thanks|thank you|thx)\b/.test(normalize(text));

            const answerQuestion = async question => {
                const value = question.trim();
                if (!value || busy) return;
                clearFollowups();
                widget.querySelector("[data-assistant-suggestions]")?.remove();
                addMessage(value, "user");
                if (isGreeting(value)) {
                    recentTopics = [];
                    addMessage("Hi! Tell me what you are trying to do, or ask a full question. I can guide you through projects, data preparation, model tests, results, hardware, admin tools, and support.", "bot", [
                        { label: "Start a research project", path: "/research" },
                        { label: "Open Data Model Lab", path: "/model-lab" },
                        { label: "Browse the help desk", path: "/help" }
                    ]);
                    return;
                }
                if (isThanks(value)) {
                    addMessage("You are welcome. You can ask a follow-up or choose a next step below.", "bot", [
                        { label: "Browse the help desk", path: "/help" },
                        { label: "Contact support", path: "/contact" }
                    ]);
                    addFollowups(recentTopics.map(id => knowledge.find(item => item.id === id)).filter(Boolean));
                    return;
                }
                const acknowledgment = normalize(value);
                if (/^(yes|yeah|yep|okay|ok|got it|that helps|no|nope)$/.test(acknowledgment) && recentTopics.length) {
                    const previousCards = recentTopics.map(id => knowledge.find(item => item.id === id)).filter(Boolean);
                    addMessage("Got it. I will keep the current topic in context. What would you like to know next?", "bot");
                    addFollowups(previousCards);
                    return;
                }
                const previousTopics = [...recentTopics];
                const result = rankKnowledge(value, recentTopics);
                if (!result.matches.length) {
                    recentTopics = [];
                    addMessage("I could not match that confidently to the local guide. Can you tell me which area you mean: project setup, data upload, model testing, results, hardware, account access, or admin tools? I can also route the issue to the Help desk.", "bot", [
                        { label: "Browse the Help desk", path: "/help" },
                        { label: "Contact support", path: "/contact" }
                    ]);
                    addFollowups([{ followups: ["How do I start a project?", "How do I test a model?", "How do I check CPU and RAM use?"] }]);
                    return;
                }
                recentTopics = result.matches.map(item => item.id);
                setBusy(true);
                showTyping();
                await new Promise(resolve => window.setTimeout(resolve, 360));
                messages.querySelector("[data-assistant-typing]")?.remove();
                const matched = result.matches;
                if (matched.length > 1) {
                    addMessage(`I found ${matched.length} parts of the guide that fit your question.`, "bot");
                    matched.forEach(item => addMessage(item.answer, "bot", item.links, item.title));
                } else {
                    const item = matched[0];
                    const previousCard = knowledge.find(card => previousTopics.includes(card.id));
                    const prior = result.followup && previousCard && !previousTopics.includes(item.id) ? `Continuing from ${previousCard.title}: ` : "";
                    addMessage(`${prior}${item.answer}`, "bot", item.links);
                }
                addFollowups(matched);
                setBusy(false);
                input.focus();
            };

            form.addEventListener("submit", event => {
                event.preventDefault();
                const value = input.value;
                input.value = "";
                answerQuestion(value);
            });
            messages.addEventListener("click", event => {
                const button = event.target.closest("[data-assistant-prompt]");
                if (button) answerQuestion(button.dataset.assistantPrompt || "");
            });
        });
    });
})();
