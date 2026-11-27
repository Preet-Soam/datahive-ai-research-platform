(() => {
    const form = document.querySelector('[data-lab-model-form]');
    if (!form) return;

    const target = document.getElementById('lab-target');
    const model = document.getElementById('lab-model');
    const compute = document.getElementById('lab-compute');
    const targetHelp = document.querySelector('[data-lab-target-help]');
    const modelHelp = document.querySelector('[data-lab-model-help]');
    const featureHelp = document.querySelector('[data-lab-feature-help]');
    const features = [...form.querySelectorAll('[data-feature-option]')];
    const featureChecks = features.map(option => option.querySelector('input'));

    const looksLikeIdentifier = name => /(^|[_\s-])(id|uuid|guid|index|row|record)([_\s-]|$)/i.test(name);

    function updateTarget() {
        const selected = target.options[target.selectedIndex];
        const selectedName = selected?.value || '';
        const distinct = Number(selected?.dataset.distinct || 0);
        features.forEach(option => {
            const input = option.querySelector('input');
            const isTarget = input.value === selectedName;
            option.hidden = isTarget;
            input.disabled = isTarget;
            if (isTarget) input.checked = false;
        });
        if (!selectedName) targetHelp.textContent = 'Select the outcome column you want to predict.';
        else if (distinct < 2) targetHelp.textContent = 'This column has fewer than two distinct values and cannot be used as a classification target.';
        else if (distinct === 2) targetHelp.textContent = 'Two distinct values detected. Logistic regression or a decision tree can model this outcome.';
        else if (distinct <= 20) targetHelp.textContent = `${distinct} distinct values detected. Use the decision tree for this multi-class outcome.`;
        else targetHelp.textContent = `${distinct} distinct values detected. Choose a target with 2 to 20 classes for this classifier.`;
        updateFeatures();
    }

    function updateModel() {
        const gpu = compute.value === 'LOCAL_GPU';
        const tree = model.querySelector('option[value="DECISION_TREE"]');
        tree.disabled = gpu;
        if (gpu && model.value === 'DECISION_TREE') model.value = 'LOGISTIC_REGRESSION';
        modelHelp.textContent = model.value === 'DECISION_TREE'
            ? 'Decision tree classifier. Supports two or more classes and caps depth at six for an interpretable baseline.'
            : 'Binary classification baseline. Learns feature weights with gradient descent.';
    }

    function updateFeatures() {
        const selected = featureChecks.filter(input => input.checked && !input.disabled).length;
        featureHelp.textContent = selected
            ? `${selected} numeric ${selected === 1 ? 'feature' : 'features'} selected. At least one input is required.`
            : 'Choose at least one numeric input. Potential IDs are left unchecked by default.';
        featureHelp.classList.toggle('is-warning', selected === 0);
    }

    featureChecks.forEach(input => {
        if (!looksLikeIdentifier(input.value)) input.checked = true;
        input.addEventListener('change', updateFeatures);
    });
    target.addEventListener('change', updateTarget);
    model.addEventListener('change', updateModel);
    compute.addEventListener('change', updateModel);
    form.addEventListener('submit', event => {
        if (!featureChecks.some(input => input.checked && !input.disabled)) {
            event.preventDefault();
            featureHelp.textContent = 'Choose at least one numeric input before starting a model test.';
            featureHelp.classList.add('is-warning');
            featureChecks.find(input => !input.disabled)?.focus();
        }
    });

    updateTarget();
    updateModel();
})();
