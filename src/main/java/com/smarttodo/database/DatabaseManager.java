package com.smarttodo.database;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

public class DatabaseManager {
    private static DatabaseManager instance;
    private final String dbUrl;
    private Connection sharedConnection;

    public DatabaseManager(String dbUrl) {
        this.dbUrl = dbUrl;
        initialize();
    }

    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            String customPath = System.getProperty("smarttodo.db.path");
            if (customPath != null && !customPath.isBlank()) {
                instance = new DatabaseManager("jdbc:sqlite:" + customPath);
                return instance;
            }

            // Local project data directory (guaranteed read/write access and portability)
            File dataDir = new File("data");
            if (!dataDir.exists()) {
                dataDir.mkdirs();
            }
            File localDb = new File(dataDir, "smarttodo.db");
            instance = new DatabaseManager("jdbc:sqlite:" + localDb.getAbsolutePath());
        }
        return instance;
    }

    public static synchronized void setInstance(DatabaseManager customInstance) {
        if (instance != null) {
            instance.close();
        }
        instance = customInstance;
    }

    public synchronized Connection getConnection() throws SQLException {
        if (sharedConnection == null || sharedConnection.isClosed()) {
            sharedConnection = DriverManager.getConnection(dbUrl);
            try (Statement stmt = sharedConnection.createStatement()) {
                stmt.execute("PRAGMA foreign_keys = ON;");
                stmt.execute("PRAGMA journal_mode = WAL;");
            }
        }
        return sharedConnection;
    }

    public String getDbUrl() {
        return dbUrl;
    }

    public void initialize() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // 1. Projects table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS projects (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    description TEXT,
                    color TEXT DEFAULT '#3B82F6',
                    icon TEXT DEFAULT 'folder',
                    created_at TEXT NOT NULL
                );
            """);

            // 2. Categories table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS categories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL UNIQUE,
                    color TEXT DEFAULT '#64748B',
                    icon TEXT DEFAULT 'tag',
                    is_system INTEGER DEFAULT 0
                );
            """);

            // 3. Tasks table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS tasks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    description TEXT,
                    priority TEXT NOT NULL DEFAULT 'MEDIUM',
                    status TEXT NOT NULL DEFAULT 'TODO',
                    is_important INTEGER NOT NULL DEFAULT 0,
                    project_id INTEGER,
                    category_id INTEGER,
                    start_date TEXT,
                    due_date TEXT,
                    due_time TEXT,
                    estimated_duration INTEGER DEFAULT 30,
                    reminder_date_time TEXT,
                    repeat_frequency TEXT DEFAULT 'NONE',
                    notes TEXT,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    completed_at TEXT,
                    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE SET NULL,
                    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE SET NULL
                );
            """);

            // 4. Subtasks table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS subtasks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    is_completed INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (task_id) REFERENCES tasks(id) ON DELETE CASCADE
                );
            """);

            // 5. Focus sessions table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS focus_sessions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER,
                    duration_minutes INTEGER NOT NULL,
                    session_type TEXT NOT NULL DEFAULT 'FOCUS',
                    completed_at TEXT NOT NULL,
                    notes TEXT,
                    FOREIGN KEY (task_id) REFERENCES tasks(id) ON DELETE SET NULL
                );
            """);

            // 6. Reminders table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS reminders (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER NOT NULL,
                    reminder_date_time TEXT NOT NULL,
                    is_triggered INTEGER NOT NULL DEFAULT 0,
                    is_dismissed INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (task_id) REFERENCES tasks(id) ON DELETE CASCADE
                );
            """);

            // 7. My Day entries table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS my_day_entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER NOT NULL,
                    entry_date TEXT NOT NULL,
                    added_at TEXT NOT NULL,
                    UNIQUE(task_id, entry_date),
                    FOREIGN KEY (task_id) REFERENCES tasks(id) ON DELETE CASCADE
                );
            """);

            // 8. App Settings table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS app_settings (
                    setting_key TEXT PRIMARY KEY,
                    setting_value TEXT NOT NULL
                );
            """);

            // 9. Kinetra AI: Assessments table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS assessments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER NOT NULL,
                    attempt_number INTEGER NOT NULL,
                    total_questions INTEGER NOT NULL,
                    correct_answers INTEGER NOT NULL DEFAULT 0,
                    score_percentage REAL NOT NULL DEFAULT 0.0,
                    passed INTEGER NOT NULL DEFAULT 0,
                    status TEXT NOT NULL DEFAULT 'IN_PROGRESS',
                    learning_suggestions TEXT,
                    task_content_hash TEXT,
                    created_at TEXT NOT NULL,
                    submitted_at TEXT,
                    FOREIGN KEY (task_id) REFERENCES tasks(id) ON DELETE CASCADE
                );
            """);

            // 10. Kinetra AI: Assessment Questions table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS assessment_questions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    assessment_id INTEGER NOT NULL,
                    question_index INTEGER NOT NULL DEFAULT 0,
                    external_question_id TEXT,
                    question_text TEXT NOT NULL,
                    option_a TEXT NOT NULL,
                    option_b TEXT NOT NULL,
                    option_c TEXT NOT NULL,
                    option_d TEXT NOT NULL,
                    correct_answer TEXT NOT NULL,
                    explanation TEXT NOT NULL,
                    difficulty TEXT NOT NULL DEFAULT 'MEDIUM',
                    topic TEXT,
                    FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE CASCADE
                );
            """);

            // 11. Kinetra AI: Assessment Answers table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS assessment_answers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    assessment_id INTEGER NOT NULL,
                    question_id INTEGER NOT NULL,
                    selected_answer TEXT,
                    is_correct INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE CASCADE,
                    FOREIGN KEY (question_id) REFERENCES assessment_questions(id) ON DELETE CASCADE
                );
            """);

            // 12. Kinetra AI: Task Verifications table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS task_verifications (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER NOT NULL UNIQUE,
                    assessment_id INTEGER,
                    verification_status TEXT NOT NULL DEFAULT 'UNVERIFIED',
                    verified_content_hash TEXT,
                    verified_at TEXT,
                    updated_at TEXT NOT NULL,
                    FOREIGN KEY (task_id) REFERENCES tasks(id) ON DELETE CASCADE,
                    FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE SET NULL
                );
            """);

            // 13. Sticky Notes table
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sticky_notes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT,
                    content TEXT NOT NULL DEFAULT '',
                    color TEXT NOT NULL DEFAULT 'YELLOW',
                    is_pinned INTEGER NOT NULL DEFAULT 0,
                    linked_task_id INTEGER,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    FOREIGN KEY (linked_task_id) REFERENCES tasks(id) ON DELETE SET NULL
                );
            """);

            // Safe schema migrations for existing tasks table
            migrateTasksTable(conn);

            // Indexes for fast querying
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_tasks_status ON tasks(status);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_tasks_due_date ON tasks(due_date);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_tasks_priority ON tasks(priority);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_tasks_project ON tasks(project_id);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_subtasks_task ON subtasks(task_id);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_my_day_date ON my_day_entries(entry_date);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_reminders_trigger ON reminders(is_triggered, is_dismissed);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_assessments_task ON assessments(task_id);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_assessment_questions_assessment ON assessment_questions(assessment_id);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_assessment_answers_assessment ON assessment_answers(assessment_id);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_task_verifications_status ON task_verifications(verification_status);");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_sticky_notes_pinned ON sticky_notes(is_pinned, updated_at);");

            // Seed default categories
            seedDefaultCategories(conn);

            // Seed default settings
            seedDefaultSettings(conn);

        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize database: " + e.getMessage(), e);
        }
    }

    private void migrateTasksTable(Connection conn) throws SQLException {
        Set<String> existingColumns = new HashSet<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(tasks)")) {
            while (rs.next()) {
                existingColumns.add(rs.getString("name").toLowerCase());
            }
        }
        try (Statement stmt = conn.createStatement()) {
            if (!existingColumns.contains("learning_objective")) {
                stmt.execute("ALTER TABLE tasks ADD COLUMN learning_objective TEXT;");
            }
            if (!existingColumns.contains("content_hash")) {
                stmt.execute("ALTER TABLE tasks ADD COLUMN content_hash TEXT;");
            }
        }
    }

    private void seedDefaultCategories(Connection conn) throws SQLException {
        String countSql = "SELECT COUNT(*) FROM categories";
        try (Statement stmt = conn.createStatement(); var rs = stmt.executeQuery(countSql)) {
            if (rs.next() && rs.getInt(1) == 0) {
                stmt.execute("""
                    INSERT INTO categories (name, color, icon, is_system) VALUES
                    ('Personal', '#EC4899', 'user', 1),
                    ('Work', '#3B82F6', 'briefcase', 1),
                    ('Education', '#8B5CF6', 'academic-cap', 1),
                    ('Development', '#10B981', 'code', 1),
                    ('Health', '#06B6D4', 'heart', 1),
                    ('Shopping', '#F59E0B', 'shopping-cart', 1);
                """);
            }
        }
    }

    private void seedDefaultSettings(Connection conn) throws SQLException {
        String countSql = "SELECT COUNT(*) FROM app_settings";
        try (Statement stmt = conn.createStatement(); var rs = stmt.executeQuery(countSql)) {
            if (rs.next() && rs.getInt(1) == 0) {
                stmt.execute("""
                    INSERT INTO app_settings (setting_key, setting_value) VALUES
                    ('theme', 'DARK'),
                    ('default_priority', 'MEDIUM'),
                    ('pomodoro_focus_minutes', '25'),
                    ('pomodoro_short_break_minutes', '5'),
                    ('pomodoro_long_break_minutes', '15'),
                    ('pomodoro_long_break_interval', '4'),
                    ('notifications_enabled', 'true'),
                    ('sound_enabled', 'true');
                """);
            }
        }
    }

    public synchronized void close() {
        if (sharedConnection != null) {
            try {
                if (!sharedConnection.isClosed()) {
                    sharedConnection.close();
                }
            } catch (SQLException e) {
                // Log or ignore on shutdown
            }
            sharedConnection = null;
        }
    }
}
