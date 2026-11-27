(() => {
    document.querySelectorAll("[data-model-form]").forEach((form) => {
        const model = form.querySelector("select[name='modelType']");
        const output = form.querySelector("[data-model-parameter-count]");
        const features = () => [...form.querySelectorAll("input[name='featureColumns']:checked")].length;
        const update = () => {
            if (!output) return;
            const count = features();
            output.textContent = model?.value === "DECISION_TREE"
                ? "Learned split thresholds + leaf class scores"
                : `${(count + 1).toLocaleString()} coefficients (${count} feature weights + bias)`;
        };
        form.addEventListener("change", update);
        form.addEventListener("input", update);
        update();
    });
})();
