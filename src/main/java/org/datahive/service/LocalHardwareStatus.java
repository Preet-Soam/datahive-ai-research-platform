package org.datahive.service;

import java.lang.management.ManagementFactory;

/** Reads host and JVM resource information for the machine running this local DataHive server. */
public final class LocalHardwareStatus {
    public Snapshot snapshot() {
        int cores = Runtime.getRuntime().availableProcessors();
        String architecture = System.getProperty("os.arch", "Unknown");
        long heapUsed = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long heapMax = Runtime.getRuntime().maxMemory();
        long totalMemory = 0;
        long freeMemory = 0;
        double cpuLoad = -1;
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean operatingSystem) {
                totalMemory = operatingSystem.getTotalMemorySize();
                freeMemory = operatingSystem.getFreeMemorySize();
                cpuLoad = operatingSystem.getCpuLoad();
            }
        } catch (LinkageError | RuntimeException ignored) {
            // Some JVMs restrict host telemetry; heap use and processor count remain available.
        }
        LocalGpuLogisticTrainer.Status gpu = new LocalGpuLogisticTrainer().status();
        return new Snapshot(cores, architecture, totalMemory, freeMemory, heapUsed, heapMax,
                cpuLoad, gpu.isAvailable(), gpu.getDeviceName(), gpu.getMemoryBytes());
    }

    public record Snapshot(int cpuCores, String architecture, long totalMemoryBytes,
                           long freeMemoryBytes, long heapUsedBytes, long heapMaxBytes,
                           double cpuLoad, boolean gpuAvailable, String gpuName,
                           long gpuMemoryBytes) { }
}
