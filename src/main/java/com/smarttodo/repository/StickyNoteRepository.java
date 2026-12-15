package com.smarttodo.repository;

import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.StickyNote;
import com.smarttodo.model.StickyNoteColor;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite persistence repository for Sticky Notes.
 */
public class StickyNoteRepository {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private final DatabaseManager databaseManager;

    public StickyNoteRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public StickyNote create(StickyNote note) throws SQLException {
        String sql = """
            INSERT INTO sticky_notes (title, content, color, is_pinned, linked_task_id, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """;
        LocalDateTime now = LocalDateTime.now();
        note.setCreatedAt(now);
        note.setUpdatedAt(now);

        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, note.getTitle());
            stmt.setString(2, note.getContent() != null ? note.getContent() : "");
            stmt.setString(3, (note.getColor() != null ? note.getColor() : StickyNoteColor.YELLOW).name());
            stmt.setInt(4, note.isPinned() ? 1 : 0);
            if (note.getLinkedTaskId() != null) {
                stmt.setLong(5, note.getLinkedTaskId());
            } else {
                stmt.setNull(5, Types.INTEGER);
            }
            stmt.setString(6, now.format(DT_FMT));
            stmt.setString(7, now.format(DT_FMT));
            stmt.executeUpdate();
            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    note.setId(rs.getLong(1));
                }
            }
        }
        return note;
    }

    public void update(StickyNote note) throws SQLException {
        String sql = """
            UPDATE sticky_notes SET
                title = ?, content = ?, color = ?, is_pinned = ?, linked_task_id = ?, updated_at = ?
            WHERE id = ?
        """;
        LocalDateTime now = LocalDateTime.now();
        note.setUpdatedAt(now);

        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, note.getTitle());
            stmt.setString(2, note.getContent() != null ? note.getContent() : "");
            stmt.setString(3, (note.getColor() != null ? note.getColor() : StickyNoteColor.YELLOW).name());
            stmt.setInt(4, note.isPinned() ? 1 : 0);
            if (note.getLinkedTaskId() != null) {
                stmt.setLong(5, note.getLinkedTaskId());
            } else {
                stmt.setNull(5, Types.INTEGER);
            }
            stmt.setString(6, now.format(DT_FMT));
            stmt.setLong(7, note.getId());
            stmt.executeUpdate();
        }
    }

    public void delete(long id) throws SQLException {
        String sql = "DELETE FROM sticky_notes WHERE id = ?";
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            stmt.executeUpdate();
        }
    }

    public Optional<StickyNote> findById(long id) throws SQLException {
        String sql = "SELECT * FROM sticky_notes WHERE id = ?";
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<StickyNote> findAll() throws SQLException {
        List<StickyNote> list = new ArrayList<>();
        String sql = "SELECT * FROM sticky_notes ORDER BY is_pinned DESC, updated_at DESC";
        Connection conn = databaseManager.getConnection();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(mapResultSet(rs));
            }
        }
        return list;
    }

    public List<StickyNote> search(String query, StickyNoteColor colorFilter) throws SQLException {
        List<StickyNote> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM sticky_notes WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (query != null && !query.trim().isEmpty()) {
            String q = "%" + query.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(COALESCE(title, '')) LIKE ? OR LOWER(content) LIKE ?) ");
            params.add(q);
            params.add(q);
        }
        if (colorFilter != null) {
            sql.append(" AND color = ? ");
            params.add(colorFilter.name());
        }
        sql.append(" ORDER BY is_pinned DESC, updated_at DESC");

        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSet(rs));
                }
            }
        }
        return list;
    }

    public int countAll() throws SQLException {
        Connection conn = databaseManager.getConnection();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM sticky_notes")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private StickyNote mapResultSet(ResultSet rs) throws SQLException {
        StickyNote note = new StickyNote();
        note.setId(rs.getLong("id"));
        note.setTitle(rs.getString("title"));
        note.setContent(rs.getString("content"));
        note.setColor(StickyNoteColor.fromString(rs.getString("color")));
        note.setPinned(rs.getInt("is_pinned") == 1);
        long linked = rs.getLong("linked_task_id");
        if (!rs.wasNull()) {
            note.setLinkedTaskId(linked);
        }
        String created = rs.getString("created_at");
        if (created != null) {
            note.setCreatedAt(LocalDateTime.parse(created, DT_FMT));
        }
        String updated = rs.getString("updated_at");
        if (updated != null) {
            note.setUpdatedAt(LocalDateTime.parse(updated, DT_FMT));
        }
        return note;
    }
}
