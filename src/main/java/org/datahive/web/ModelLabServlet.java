package org.datahive.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.datahive.config.AppStorage;
import org.datahive.dao.DatasetDao;
import org.datahive.model.Dataset;
import org.datahive.model.Role;
import org.datahive.model.User;
import org.datahive.service.CsvProfiler;
import org.datahive.service.LocalGpuLogisticTrainer;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

/** Presents a permission-scoped dataset preview and a local model test setup. */
@WebServlet(name = "ModelLabServlet", urlPatterns = "/model-lab")
public final class ModelLabServlet extends HttpServlet {
    private final DatasetDao datasetDao = new DatasetDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        User user = (User) request.getAttribute("currentUser");
        if (user.getRole() != Role.RESEARCHER) {
            response.sendRedirect(request.getContextPath() + "/admin?tab=activity");
            return;
        }
        try {
            List<Dataset> datasets = datasetDao.findVisibleTo(user);
            request.setAttribute("datasets", datasets);
            request.setAttribute("activePage", "model-lab");
            request.setAttribute("initials", initials(user.getFullName()));
            request.setAttribute("localGpuStatus", new LocalGpuLogisticTrainer().status());

            String requestedId = request.getParameter("dataset");
            Dataset selected = null;
            if (requestedId != null && !requestedId.isBlank()) {
                long id = positiveId(requestedId);
                selected = datasetDao.findVisibleById(id, user).orElse(null);
                if (selected == null) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND, "Dataset not found");
                    return;
                }
            } else if (!datasets.isEmpty()) {
                selected = datasets.get(0);
            }
            if (selected != null) {
                request.setAttribute("selectedDataset", selected);
                try {
                    Path uploadRoot = AppStorage.uploadDirectory();
                    Path datasetFile = uploadRoot.resolve(selected.getStoredFilename()).normalize();
                    if (!datasetFile.startsWith(uploadRoot)) throw new IOException("Invalid saved dataset path");
                    CsvProfiler.Table table = new CsvProfiler().readTable(datasetFile);
                    request.setAttribute("previewHeaders", table.headers());
                    request.setAttribute("previewRows", table.rows().stream().limit(12).toList());
                    request.setAttribute("previewRowCount", table.rows().size());
                } catch (IOException exception) {
                    request.setAttribute("previewError", "The saved dataset could not be previewed. Re-upload a readable file from Datasets.");
                }
            }
            request.getRequestDispatcher("/WEB-INF/views/model-lab.jsp").forward(request, response);
        } catch (NumberFormatException exception) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid dataset identifier");
        } catch (SQLException exception) {
            throw new ServletException("Could not prepare the local model test environment", exception);
        }
    }

    private static long positiveId(String value) {
        long id = Long.parseLong(value);
        if (id < 1) throw new NumberFormatException("Identifier must be positive");
        return id;
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) return "DH";
        String[] parts = name.trim().split("\\s+");
        return (parts[0].substring(0, 1) + (parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : ""))
                .toUpperCase(Locale.ROOT);
    }
}
