import java.sql.*;
import java.util.*;


public class DatabaseManager {
    // Database Constants
    private static final String DB_FILE = "quiz_management.db";
    private static final String DB_URL = "jdbc:sqlite:" + DB_FILE;
    private Connection conn;

    
    public static class User {
        public final int id;
        public final String username;
        public final boolean isAdmin;
        public final String fullName;

        public User(int id, String username, boolean isAdmin, String fullName) {
            this.id = id;
            this.username = username;
            this.isAdmin = isAdmin;
            this.fullName = fullName;
        }
    }

    
    public static class Subject {
        public final int id;
        public final String name;
        public final String description;
        public final String category;

        public Subject(int id, String name, String description, String category) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.category = category;
        }
    }

    
    public static class Question {
        public final int id;
        public final int subjectId;
        public final String question;
        public final String optionA, optionB, optionC, optionD;
        public final String correctAnswer;
        public final String explanation;

        public Question(int id, int subjectId, String question, String optionA, String optionB,
                        String optionC, String optionD, String correctAnswer, String explanation) {
            this.id = id;
            this.subjectId = subjectId;
            this.question = question;
            this.optionA = optionA;
            this.optionB = optionB;
            this.optionC = optionC;
            this.optionD = optionD;
            this.correctAnswer = correctAnswer;
            this.explanation = explanation;
        }
    }


    public DatabaseManager() {
        initDb();
    }

    private void fatal(String message) {
        System.err.println("FATAL ERROR (DB Layer): " + message);
        javax.swing.JOptionPane.showMessageDialog(null, message, "Fatal Database Error", javax.swing.JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }

    /* ===================== DATABASE INITIALIZATION ===================== */

    private void initDb() {
        try {
            Class.forName("org.sqlite.JDBC");
            conn = DriverManager.getConnection(DB_URL);
            conn.setAutoCommit(true);
            createTablesIfNeeded();
        } catch (Exception e) {
            fatal("Database initialization failed: " + e.getMessage());
        }
    }

    private void createTablesIfNeeded() throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");

            // Users table
            st.execute("""
                CREATE TABLE IF NOT EXISTS users (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  username TEXT NOT NULL UNIQUE,
                  password TEXT NOT NULL,
                  is_admin INTEGER DEFAULT 0,
                  full_name TEXT,
                  email TEXT,
                  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
            """);

            // Subjects table
            st.execute("""
                CREATE TABLE IF NOT EXISTS subjects (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  name TEXT NOT NULL UNIQUE,
                  description TEXT,
                  category TEXT,
                  created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
            """);

            // Questions table
            st.execute("""
                CREATE TABLE IF NOT EXISTS questions (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  subject_id INTEGER,
                  question TEXT NOT NULL,
                  option_a TEXT NOT NULL,
                  option_b TEXT NOT NULL,
                  option_c TEXT NOT NULL,
                  option_d TEXT NOT NULL,
                  correct_answer CHAR(1) NOT NULL,
                  explanation TEXT,
                  difficulty INTEGER DEFAULT 1,
                  points INTEGER DEFAULT 10,
                  FOREIGN KEY(subject_id) REFERENCES subjects(id) ON DELETE CASCADE
                )
            """);

            // Quiz results table
            st.execute("""
                CREATE TABLE IF NOT EXISTS quiz_results (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  user_id INTEGER,
                  subject_id INTEGER,
                  score INTEGER,
                  total_questions INTEGER,
                  percentage REAL,
                  time_taken INTEGER,
                  completed_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                  FOREIGN KEY(user_id) REFERENCES users(id),
                  FOREIGN KEY(subject_id) REFERENCES subjects(id)
                )
            """);

            // Create default admin user and content
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users WHERE username='admin'")) {
                if (rs.next() && rs.getInt(1) == 0) {
                    st.execute("INSERT INTO users(username,password,is_admin,full_name,email) VALUES('admin','admin123',1,'System Administrator','admin@quizsystem.com')");
                }
            }
            try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM subjects")) {
                if (rs.next() && rs.getInt(1) == 0) {
                    st.execute("INSERT INTO subjects(name,description,category) VALUES('Mathematics','Advanced mathematics and problem solving','STEM')");
                    st.execute("INSERT INTO subjects(name,description,category) VALUES('Computer Science','Programming and computer fundamentals','STEM')");
                    st.execute("INSERT INTO subjects(name,description,category) VALUES('Science','Physics, Chemistry and Biology','STEM')");
                    st.execute("INSERT INTO subjects(name,description,category) VALUES('History','World history and civilizations','Humanities')");
                    st.execute("INSERT INTO subjects(name,description,category) VALUES('Business','Business management and economics','Business')");
                    
                }
            }
        }
    }

    

    /* ===================== CRUD OPERATIONS ===================== */

    public Optional<User> authenticate(String username, String password) throws SQLException {
        String sql = "SELECT id, username, is_admin, full_name FROM users WHERE username=? AND password=?";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setString(1, username);
            p.setString(2, password);
            try (ResultSet rs = p.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new User(
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getInt("is_admin") == 1,
                        rs.getString("full_name")
                    ));
                }
            }
        }
        return Optional.empty();
    }

    public void registerUser(String username, String password, String fullName) throws SQLException {
        String sql = "INSERT INTO users(username,password,full_name) VALUES(?,?,?)";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setString(1, username);
            p.setString(2, password);
            p.setString(3, fullName);
            p.executeUpdate();
        }
    }

    public List<Subject> getAllSubjects() throws SQLException {
        List<Subject> subjects = new ArrayList<>();
        String sql = "SELECT id, name, description, category FROM subjects ORDER BY name";
        try (PreparedStatement p = conn.prepareStatement(sql);
             ResultSet rs = p.executeQuery()) {
            while (rs.next()) {
                subjects.add(new Subject(
                    rs.getInt("id"),
                    rs.getString("name"),
                    rs.getString("description"),
                    rs.getString("category")
                ));
            }
        }
        return subjects;
    }

    public List<Question> getQuizQuestions(int subjectId, int limit) throws SQLException {
        List<Question> questions = new ArrayList<>();
        String sql = "SELECT id, question, option_a, option_b, option_c, option_d, correct_answer, explanation " +
                     "FROM questions WHERE subject_id=? ORDER BY RANDOM() LIMIT ?";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setInt(1, subjectId);
            p.setInt(2, limit);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    questions.add(new Question(
                        rs.getInt("id"),
                        subjectId,
                        rs.getString("question"),
                        rs.getString("option_a"),
                        rs.getString("option_b"),
                        rs.getString("option_c"),
                        rs.getString("option_d"),
                        rs.getString("correct_answer"),
                        rs.getString("explanation")
                    ));
                }
            }
        }
        return questions;
    }

    public void saveQuizResult(int userId, int subjectId, int score, int total, int timeTaken) throws SQLException {
        double percentage = total == 0 ? 0 : (score * 100.0 / total);
        String sql = "INSERT INTO quiz_results(user_id, subject_id, score, total_questions, percentage, time_taken) VALUES(?,?,?,?,?,?)";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setInt(1, userId);
            p.setInt(2, subjectId);
            p.setInt(3, score);
            p.setInt(4, total);
            p.setDouble(5, percentage);
            p.setInt(6, timeTaken);
            p.executeUpdate();
        }
    }

    // Admin methods (Subjects)
    public int addSubject(String name, String desc, String category) throws SQLException {
        String sql = "INSERT INTO subjects(name,description,category) VALUES(?,?,?)";
        try (PreparedStatement p = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, name);
            p.setString(2, desc);
            p.setString(3, category);
            p.executeUpdate();
            ResultSet k = p.getGeneratedKeys();
            return k.next() ? k.getInt(1) : -1;
        }
    }

    public void editSubject(int id, String name, String desc, String category) throws SQLException {
        String sql = "UPDATE subjects SET name=?, description=?, category=? WHERE id=?";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setString(1, name);
            p.setString(2, desc);
            p.setString(3, category);
            p.setInt(4, id);
            p.executeUpdate();
        }
    }

    public void deleteSubject(int id) throws SQLException {
        String sql = "DELETE FROM subjects WHERE id=?";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setInt(1, id);
            p.executeUpdate();
        }
    }

    // Admin methods (Questions)
    public int addQuestion(int subjectId, String q, String a, String b, String c, String d, String correct, String explanation) throws SQLException {
        String sql = "INSERT INTO questions(subject_id,question,option_a,option_b,option_c,option_d,correct_answer,explanation) VALUES(?,?,?,?,?,?,?,?)";
        try (PreparedStatement p = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            p.setInt(1, subjectId);
            p.setString(2, q);
            p.setString(3, a);
            p.setString(4, b);
            p.setString(5, c);
            p.setString(6, d);
            p.setString(7, correct);
            p.setString(8, explanation);
            p.executeUpdate();
            ResultSet k = p.getGeneratedKeys();
            return k.next() ? k.getInt(1) : -1;
        }
    }

    public void editQuestion(int id, int subjectId, String q, String a, String b, String c, String d, String correct, String explanation) throws SQLException {
        String sql = "UPDATE questions SET subject_id=?, question=?, option_a=?, option_b=?, option_c=?, option_d=?, correct_answer=?, explanation=? WHERE id=?";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setInt(1, subjectId);
            p.setString(2, q);
            p.setString(3, a);
            p.setString(4, b);
            p.setString(5, c);
            p.setString(6, d);
            p.setString(7, correct);
            p.setString(8, explanation);
            p.setInt(9, id);
            p.executeUpdate();
        }
    }

    public void deleteQuestion(int id) throws SQLException {
        String sql = "DELETE FROM questions WHERE id=?";
        try (PreparedStatement p = conn.prepareStatement(sql)) {
            p.setInt(1, id);
            p.executeUpdate();
        }
    }

    public ResultSet executeQuery(String sql, Object... params) throws SQLException {
        PreparedStatement p = conn.prepareStatement(sql);
        for (int i = 0; i < params.length; i++) {
            p.setObject(i + 1, params[i]);
        }
        return p.executeQuery();
    }
}