(() => {
    const panel = document.querySelector("[data-compute-monitor]");
    if (!panel) return;
    const endpoint = panel.dataset.endpoint;
    const get = (name) => panel.querySelector(`[data-compute-${name}]`);
    const formatBytes = (value) => {
        if (!Number.isFinite(value) || value <= 0) return "Not reported";
        const units = ["B", "GB", "TB"];
        let size = value, unit = 0;
        while (size >= 1024 && unit < units.length - 1) { size /= 1024; unit++; }
        return `${size.toFixed(unit === 0 ? 0 : 1)} ${units[unit]}`;
    };
    const setMeter = (node, percent) => {
        if (node) node.style.width = `${Math.max(0, Math.min(100, Number(percent) || 0))}%`;
    };
    async function refresh() {
        try {
            const response = await fetch(endpoint, { credentials: "same-origin", cache: "no-store", headers: { Accept: "application/json" } });
            if (!response.ok) throw new Error("Resource information is unavailable");
            const data = await response.json();
            const cpu = data.cpuUsagePercent;
            get("cpu").textContent = `${data.cpuCores} logical cores  |  ${data.architecture}`;
            get("cpu-usage").textContent = cpu == null ? "CPU load unavailable on this JVM" : `Host CPU load ${cpu.toFixed(1)}%`;
            setMeter(get("cpu-meter"), cpu);
            const ramUsed = Math.max(0, data.totalMemoryBytes - data.freeMemoryBytes);
            const ramPercent = data.totalMemoryBytes ? 100 * ramUsed / data.totalMemoryBytes : null;
            get("ram").textContent = formatBytes(data.totalMemoryBytes);
            get("ram-usage").textContent = ramPercent == null ? "System memory usage unavailable" : `${formatBytes(ramUsed)} in use  |  ${ramPercent.toFixed(1)}%`;
            setMeter(get("ram-meter"), ramPercent);
            get("gpu").textContent = data.gpuAvailable ? data.gpuName : "No OpenCL GPU detected";
            get("gpu-memory").textContent = data.gpuAvailable ? `${formatBytes(data.gpuMemoryBytes)} device memory  |  supported for logistic regression` : "CPU training is ready";
            setMeter(get("gpu-meter"), 0);
            const heapPercent = data.heapMaxBytes ? 100 * data.heapUsedBytes / data.heapMaxBytes : 0;
            get("heap").textContent = `${formatBytes(data.heapMaxBytes)} max heap`;
            get("heap-usage").textContent = `${formatBytes(data.heapUsedBytes)} currently used  |  ${heapPercent.toFixed(1)}%`;
            setMeter(get("heap-meter"), heapPercent);
        } catch (_) {
            get("cpu").textContent = "Resource status unavailable";
            get("ram").textContent = "Resource status unavailable";
            get("gpu").textContent = "Resource status unavailable";
            get("heap").textContent = "Resource status unavailable";
        }
    }
    refresh();
    window.setInterval(refresh, 5000);
})();
