package org.datahive.web;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.datahive.service.LocalHardwareStatus;

import java.io.IOException;
import java.util.Locale;

/** Small local-only endpoint used to refresh the resource panel in the training workspace. */
@WebServlet(name = "ComputeStatusServlet", urlPatterns = "/compute-status")
public final class ComputeStatusServlet extends HttpServlet {
    private final LocalHardwareStatus hardware = new LocalHardwareStatus();

    @Override protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        var status = hardware.snapshot();
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
        String cpu = status.cpuLoad() < 0 ? "null" : String.format(Locale.ROOT, "%.1f", status.cpuLoad() * 100);
        response.getWriter().printf(Locale.ROOT,
                "{\"cpuCores\":%d,\"architecture\":\"%s\",\"totalMemoryBytes\":%d,\"freeMemoryBytes\":%d," +
                        "\"heapUsedBytes\":%d,\"heapMaxBytes\":%d,\"cpuUsagePercent\":%s," +
                        "\"gpuAvailable\":%s,\"gpuName\":\"%s\",\"gpuMemoryBytes\":%d}",
                status.cpuCores(), escape(status.architecture()), status.totalMemoryBytes(), status.freeMemoryBytes(),
                status.heapUsedBytes(), status.heapMaxBytes(), cpu, status.gpuAvailable(),
                escape(status.gpuName()), status.gpuMemoryBytes());
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", " ").replace("\n", " ");
    }
}
