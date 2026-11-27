(() => {
    const datasetSelect = document.querySelector("#experiment-dataset");
    const targetSelect = document.querySelector("#target-column");
    const featureList = document.querySelector("[data-feature-list]");
    const featureHint = document.querySelector("[data-feature-hint]");
    const catalog = document.querySelector("[data-dataset-catalog]");
    const modelSelect = document.querySelector("#model-type");
    const logisticParameters = document.querySelector("[data-logistic-parameters]");
    const modelHint = document.querySelector("[data-model-hint]");
    const targetHint = document.querySelector("[data-target-hint]");
    const reproducibilityNote = document.querySelector("[data-reproducibility-note]");
    const backendSelect = document.querySelector("#execution-backend");
    const localGpuNote = document.querySelector("[data-local-gpu-note]");
    const treeOption = modelSelect?.querySelector("option[value='DECISION_TREE']");
    const advisorTitle = document.querySelector("[data-advisor-title]");
    const advisorCopy = document.querySelector("[data-advisor-copy]");
    const advisorRows = document.querySelector("[data-advisor-rows]");
    const advisorTarget = document.querySelector("[data-advisor-target]");
    const advisorFeatures = document.querySelector("[data-advisor-features]");
    if (!datasetSelect || !targetSelect || !featureList || !catalog) return;

    if (localGpuNote) localGpuNote.dataset.defaultMessage = localGpuNote.textContent.trim();

    const numericTypes = new Set(["INTEGER", "DECIMAL"]);
    let currentColumns = [];
    let currentRowCount = 0;

    const makeOption = (value, label) => {
        const option = document.createElement("option");
        option.value = value;
        option.textContent = label;
        return option;
    };

    function renderFeatures(targetName, selectedNames) {
        featureList.replaceChildren();
        const eligible = currentColumns.filter(column =>
            numericTypes.has(column.type) && column.name !== targetName);
        if (!eligible.length) {
            featureHint.textContent = "No numeric inputs are available for this target. Choose another target or dataset.";
            updateAdvisor();
            return;
        }
        const idLike = eligible.filter(column => isIdLike(column.name));
        featureHint.textContent = "Choose the numeric inputs for the model. Potential ID columns start unchecked; review them before training.";
        for (const column of eligible) {
            const label = document.createElement("label");
            label.className = "feature-choice";
            const checkbox = document.createElement("input");
            checkbox.type = "checkbox";
            checkbox.name = "featureColumns";
            checkbox.value = column.name;
            checkbox.checked = selectedNames ? selectedNames.has(column.name) : !isIdLike(column.name);
            const copy = document.createElement("span");
            const name = document.createElement("strong");
            name.textContent = column.name;
            const type = document.createElement("small");
            type.textContent = isIdLike(column.name) ? "possible identifier - review" : column.type.toLowerCase();
            copy.append(name, type);
            label.append(checkbox, copy);
            featureList.append(label);
        }
        if (!eligible.some(column => selectedNames ? selectedNames.has(column.name) : !isIdLike(column.name))) {
            const firstUsable = eligible.find(column => !isIdLike(column.name)) || eligible[0];
            featureList.querySelector(`input[value="${CSS.escape(firstUsable.name)}"]`).checked = true;
        }
        updateAdvisor();
    }

    function isIdLike(name) {
        return /(^|[\s_-])(id|uuid|guid|index|serial|row.?num)([\s_-]|$)/i.test(name) || /^(id|uuid|guid|index|serial)$/i.test(name);
    }

    function updateAdvisor() {
        const target = currentColumns.find(column => column.name === targetSelect.value);
        const selectedFeatures = [...featureList.querySelectorAll("input[name='featureColumns']:checked")];
        const numericCount = currentColumns.filter(column => numericTypes.has(column.type) && column.name !== targetSelect.value).length;
        const classes = target ? target.distinctCount : 0;
        if (!datasetSelect.value || !target) {
            if (advisorTitle) advisorTitle.textContent = "Select a dataset to get started";
            if (advisorCopy) advisorCopy.textContent = "Choose a profiled CSV and DataHive will summarize its size, target suitability, and numeric inputs before training.";
            if (advisorRows) advisorRows.textContent = "Dataset size: waiting for a selection";
            if (advisorTarget) advisorTarget.textContent = "Target guidance: choose what the model should predict";
            if (advisorFeatures) advisorFeatures.textContent = "Input guidance: numeric columns are available as model features";
            return;
        }

        const rowLabel = `${currentRowCount.toLocaleString()} rows across ${currentColumns.length} columns`;
        const missingTarget = target.missingCount;
        let headline, advice;
        if (classes < 2) {
            headline = "This target needs more than one class";
            advice = "Choose a label column with at least two distinct values. DataHive trains classification models.";
        } else if (classes === 2) {
            headline = "Binary classification is ready to explore";
            advice = "Logistic regression is a clear baseline for two classes. Run a decision tree as a second experiment to compare approaches.";
        } else if (classes <= 20) {
            headline = "Multiclass classification is supported";
            advice = "The decision tree supports this number of classes. Logistic regression is limited to two classes.";
        } else {
            headline = "Review this target before training";
            advice = "This column has more than 20 distinct values. It may be continuous or too high-cardinality for the current classifiers; choose a lower-cardinality label.";
        }
        if (currentRowCount < 30) advice += " The dataset is small, so treat the held-out scores as an early signal.";
        if (advisorTitle) advisorTitle.textContent = headline;
        if (advisorCopy) advisorCopy.textContent = advice;
        if (advisorRows) advisorRows.textContent = `Dataset profile: ${rowLabel}${missingTarget ? `; ${missingTarget.toLocaleString()} target values are missing` : "; no target values are missing"}`;
        if (advisorTarget) advisorTarget.textContent = `Target profile: ${classes.toLocaleString()} distinct classes; ${missingTarget.toLocaleString()} rows without a target will be skipped`;
        if (advisorFeatures) advisorFeatures.textContent = numericCount
            ? `Model inputs: ${selectedFeatures.length} of ${numericCount} numeric columns selected; missing feature values are filled from training data`
            : "Model inputs: no numeric columns are available besides this target";
    }

    function updateDataset() {
        const source = catalog.querySelector(`[data-training-dataset="${CSS.escape(datasetSelect.value)}"]`);
        targetSelect.replaceChildren(makeOption("", "Choose a target column"));
        featureList.replaceChildren();
        currentColumns = [];
        currentRowCount = 0;
        if (!source) {
            targetSelect.disabled = true;
            featureHint.textContent = "Select a dataset to see its numeric columns.";
            updateAdvisor();
            return;
        }
        currentRowCount = Number(source.dataset.rowCount) || 0;
        currentColumns = Array.from(source.querySelectorAll("[data-column-name]"), column => ({
            name: column.dataset.columnName,
            type: column.dataset.columnType,
            distinctCount: Number(column.dataset.distinctCount) || 0,
            missingCount: Number(column.dataset.missingCount) || 0
        }));
        targetSelect.disabled = false;
        for (const column of currentColumns) {
            targetSelect.append(makeOption(column.name, `${column.name} | ${column.type.toLowerCase()} | ${column.distinctCount} distinct`));
        }
        const preferredTarget = currentColumns.find(column => !numericTypes.has(column.type)) || currentColumns.at(-1);
        if (preferredTarget) targetSelect.value = preferredTarget.name;
        renderFeatures(targetSelect.value);
    }

    function updateModel() {
        const tree = modelSelect?.value === "DECISION_TREE";
        if (logisticParameters) logisticParameters.hidden = tree;
        if (modelHint) modelHint.textContent = tree
            ? "A CART decision tree learns readable threshold splits using Gini impurity. It supports two or more target classes and is capped at depth 6 for this local demo."
            : "Logistic regression learns feature weights with gradient descent. Use it when your target has exactly two classes.";
        if (targetHint) targetHint.textContent = tree
            ? "Choose the label column. The decision tree can classify two or more classes. Numeric fields can be selected below as model inputs."
            : "Choose the label column. Logistic regression requires exactly two classes, such as yes/no. Numeric fields can be selected below as model inputs.";
        if (reproducibilityNote) reproducibilityNote.innerHTML = tree
            ? "<strong>Maximum tree depth: 6</strong><small>Depth is capped to keep the model compact and reduce overfitting.</small>"
            : "<strong>Seed 42</strong><small>Repeating the same setup keeps the split deterministic.</small>";
    }

    function updateBackend() {
        const localGpu = backendSelect?.value === "LOCAL_GPU";
        if (treeOption) treeOption.disabled = localGpu;
        if (localGpu && modelSelect?.value === "DECISION_TREE") modelSelect.value = "LOGISTIC_REGRESSION";
        if (localGpuNote) {
            const deviceOption = backendSelect?.querySelector("option[value='LOCAL_GPU']");
            localGpuNote.textContent = localGpu
                ? `Training will run locally using ${deviceOption?.textContent?.replace(/^Local GPU \(OpenCL\)\s*\|\s*/, "") || "the detected OpenCL GPU"}. GPU runs currently support logistic regression.`
                : localGpuNote.dataset.defaultMessage || localGpuNote.textContent;
        }
        updateModel();
        if (reproducibilityNote && localGpu) reproducibilityNote.innerHTML =
            "<strong>Local OpenCL GPU logistic regression</strong><small>The feature matrix is trained on the detected GPU. The split remains stratified with seed 42.</small>";
    }

    datasetSelect.addEventListener("change", updateDataset);
    featureList.addEventListener("change", updateAdvisor);
    targetSelect.addEventListener("change", () => {
        const selectedNames = new Set([...featureList.querySelectorAll("input[name='featureColumns']:checked")].map(input => input.value));
        renderFeatures(targetSelect.value, selectedNames);
    });
    modelSelect?.addEventListener("change", updateModel);
    backendSelect?.addEventListener("change", updateBackend);
    updateDataset();
    updateBackend();
})();
