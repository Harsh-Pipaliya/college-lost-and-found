package campus.lostfound;

import java.time.LocalDate;

public record Item(long id, long reporterId, String reporterName, ReportType type, String title,
                   String category, String location, LocalDate date, String description, ItemStatus status) {}
