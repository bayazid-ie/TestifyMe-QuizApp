import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;


public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception e) {
                e.printStackTrace();
            }
            new QuizApp().start();
        });
    }
}

/* ===================== QUIZ APPLICATION (UI/Logic) ===================== */
class QuizApp {
    // Database and Data Models are now external
    private final DatabaseManager dbManager;
    private DatabaseManager.User currentUser = null;
    
    
    private static class User extends DatabaseManager.User {
        User(int id, String username, boolean isAdmin, String fullName) { super(id, username, isAdmin, fullName); }
    }
    private static class Subject extends DatabaseManager.Subject {
        Subject(int id, String name, String description, String category) { super(id, name, description, category); }
    }
    private static class Question extends DatabaseManager.Question {
        Question(int id, int subjectId, String question, String optionA, String optionB, String optionC, String optionD, String correctAnswer, String explanation) {
            super(id, subjectId, question, optionA, optionB, optionC, optionD, correctAnswer, explanation);
        }
    }

    // Color 
    private final Color PRIMARY_DARK = new Color(30, 58, 138);
    private final Color PRIMARY = new Color(37, 99, 235);
    private final Color PRIMARY_LIGHT = new Color(59, 130, 246);
    private final Color SECONDARY = new Color(107, 114, 128);
    private final Color SUCCESS = new Color(16, 185, 129);
    private final Color WARNING = new Color(245, 158, 11);
    private final Color ERROR = new Color(239, 68, 68);
    private final Color BACKGROUND = new Color(249, 250, 251);
    private final Color CARD_BG = Color.WHITE;
    private final Color TEXT_PRIMARY = new Color(31, 41, 55);
    private final Color TEXT_SECONDARY = new Color(107, 114, 128);
    
    // Typography
    private final Font FONT_H1 = new Font("Segoe UI", Font.BOLD, 32);
    private final Font FONT_H2 = new Font("Segoe UI", Font.BOLD, 24);
    private final Font FONT_H3 = new Font("Segoe UI", Font.BOLD, 20);
    private final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 14);
    private final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    private final Font FONT_BUTTON = new Font("Segoe UI", Font.BOLD, 14);

    // Main frame and layout
    private JFrame frame;
    private CardLayout cards;
    private JPanel root;

    // Panel identifiers
    private static final String LOGIN = "login";
    private static final String DASH = "dashboard";
    private static final String SUBJECTS = "subjects";
    private static final String QUIZ = "quiz";
    private static final String RESULTS = "results";
    private static final String LEADERBOARD = "leaderboard";
    private static final String ADMIN = "admin";

    // Data caches
    private List<Subject> subjects = new ArrayList<>();
    
    // Quiz runtime data
    private List<Question> quizQuestions = new ArrayList<>();
    private Map<Integer, String> answersMap = new HashMap<>();
    private int currentIndex = 0;
    private int secondsPerQuestion = 30;
    private javax.swing.Timer swingTimer;
    private int timeLeft;
    private int score = 0;
    private Subject currentQuizSubject = null;

    
    private JTextField loginUserField;
    private JPasswordField loginPassField;
    private JPanel subjectsGridPanel;
    private JLabel quizSubjectLabel;
    private JLabel questionLabel;
    private JRadioButton[] optionButtons = new JRadioButton[4];
    private ButtonGroup optionGroup;
    private JLabel quizProgressLabel;
    private JLabel quizTimerLabel;
    private JLabel resultsSummaryLabel;
    private DefaultTableModel leaderboardModel;
    private JTable adminSubjectsTable;
    private DefaultTableModel adminSubjectsModel;
    private JTable adminQuestionsTable;
    private DefaultTableModel adminQuestionsModel;
    private JTable adminUsersTable;
    private DefaultTableModel adminUsersModel;
    

    private JPanel loginPanel;
    private JPanel dashboardPanel;
    private JPanel subjectsPanel;
    private JPanel quizPanel;
    private JPanel resultsPanel;
    private JPanel leaderboardPanel;
    private JPanel adminPanel;
    
    
    private JButton prevBtn, nextBtn, submitBtn;


    
    QuizApp() {
        // Initialize Data layer 
        this.dbManager = new DatabaseManager();
    }

    void start() {
        buildUI();
        loadSubjects();
        showLoginPanel(); // Start with login panel
    }

    /* ===================== DATABASE WRAPPERS ===================== */
    
    private void loadSubjects() {
        subjects.clear();
        try {
            List<DatabaseManager.Subject> dbSubjects = dbManager.getAllSubjects();
            for (DatabaseManager.Subject s : dbSubjects) {
                // Map the external Subject model to the internal alias/cache model
                subjects.add(new Subject(s.id, s.name, s.description, s.category));
            }
        } catch (SQLException ex) {
            showError("Failed to load subjects: " + ex.getMessage());
        }
        refreshSubjectsGrid();
        refreshAdminSubjectsTable();
    }
    
    private Optional<User> authenticate(String username, String password) {
        try {
            Optional<DatabaseManager.User> dbUser = dbManager.authenticate(username, password);
            if (dbUser.isPresent()) {
                DatabaseManager.User u = dbUser.get();
                return Optional.of(new User(u.id, u.username, u.isAdmin, u.fullName));
            }
        } catch (SQLException e) {
            showError("Authentication error: " + e.getMessage());
        }
        return Optional.empty();
    }
    
    private boolean registerUser(String username, String password, String fullName) {
        try {
            dbManager.registerUser(username, password, fullName);
            return true;
        } catch (SQLException e) {
            showError("Registration failed: " + e.getMessage());
            return false;
        }
    }
    
    private void saveQuizResult(int userId, int subjectId, int score, int total, int timeTaken) {
        try {
            dbManager.saveQuizResult(userId, subjectId, score, total, timeTaken);
        } catch (SQLException ex) {
            showError("Failed to save quiz result: " + ex.getMessage());
        }
    }
    
    // Database CRUD for Admin panel (wrappers)
    private int addSubject(String name, String desc, String category) throws SQLException {
        return dbManager.addSubject(name, desc, category);
    }

    private void editSubject(int id, String name, String desc, String category) throws SQLException {
        dbManager.editSubject(id, name, desc, category);
    }

    private void deleteSubject(int id) throws SQLException {
        dbManager.deleteSubject(id);
    }

    private int addQuestion(int subjectId, String q, String a, String b, String c, String d, String correct, String explanation) throws SQLException {
        return dbManager.addQuestion(subjectId, q, a, b, c, d, correct, explanation);
    }

    private void editQuestion(int id, int subjectId, String q, String a, String b, String c, String d, String correct, String explanation) throws SQLException {
        dbManager.editQuestion(id, subjectId, q, a, b, c, d, correct, explanation);
    }

    private void deleteQuestion(int id) throws SQLException {
        dbManager.deleteQuestion(id);
    }

    /* ===================== USER INTERFACE ===================== */

    private void buildUI() {
        frame = new JFrame("Testify Me-Test Your Self");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1400, 900);
        frame.setLocationRelativeTo(null);
        frame.getContentPane().setBackground(BACKGROUND);
        frame.setLayout(new BorderLayout());

        
        try {
            frame.setIconImage(new ImageIcon("quiz_icon.png").getImage());
        } catch (Exception e) {
            
        }

        cards = new CardLayout();
        root = new JPanel(cards);
        root.setBackground(BACKGROUND);

        // Initialize all panels 
        loginPanel = createLoginPanel();
        dashboardPanel = new JPanel(); 
        subjectsPanel = new JPanel(); 
        quizPanel = new JPanel(); 
        resultsPanel = new JPanel(); 
        leaderboardPanel = new JPanel();
        adminPanel = new JPanel(); 

        root.add(loginPanel, LOGIN);
        root.add(dashboardPanel, DASH);
        root.add(subjectsPanel, SUBJECTS);
        root.add(quizPanel, QUIZ);
        root.add(resultsPanel, RESULTS);
        root.add(leaderboardPanel, LEADERBOARD);
        root.add(adminPanel, ADMIN);

        frame.add(root, BorderLayout.CENTER);
        frame.setVisible(true);
    }

    private void showLoginPanel() {
        cards.show(root, LOGIN);
    }

    /* ------------------ Login Panel ------------------ */
    private JPanel createLoginPanel() {
        JPanel mainPanel = new JPanel(new GridBagLayout());
        mainPanel.setBackground(BACKGROUND);

        // Left side - Branding
        JPanel leftPanel = new JPanel(new GridBagLayout());
        leftPanel.setBackground(PRIMARY_DARK);
        leftPanel.setPreferredSize(new Dimension(500, 0));
        
        JLabel brandLabel = new JLabel("<html><div style='text-align:center; color:white;'>"
            + "<h1 style='font-size:42px; margin:0;'>Testify<span style='color:#60a5fa;'>Me</span></h1>"
            + "<p style='font-size:16px; opacity:0.8;'>Enterprise Assessment Platform</p>"
            + "</div></html>", SwingConstants.CENTER);
        brandLabel.setFont(FONT_H1);
        
        JLabel featuresLabel = new JLabel("<html><div style='color:white; text-align:left; padding:20px;'>"
            + "<p style='font-size:14px;'><strong>✓</strong> Professional Assessment Tools</p>"
            + "<p style='font-size:14px;'><strong>✓</strong> Real-time Analytics</p>"
            + "<p style='font-size:14px;'><strong>✓</strong> Comprehensive Reporting</p>"
            + "<p style='font-size:14px;'><strong>✓</strong> Secure & Scalable</p>"
            + "</div></html>");
        
        GridBagConstraints gbcLeft = new GridBagConstraints();
        gbcLeft.gridx = 0; gbcLeft.gridy = 0;
        gbcLeft.insets = new Insets(0, 0, 40, 0);
        leftPanel.add(brandLabel, gbcLeft);
        
        gbcLeft.gridy = 1;
        gbcLeft.insets = new Insets(20, 0, 0, 0);
        leftPanel.add(featuresLabel, gbcLeft);

        // Right side - Login Form
        JPanel rightPanel = new JPanel(new GridBagLayout());
        rightPanel.setBackground(CARD_BG);
        rightPanel.setBorder(new EmptyBorder(60, 60, 60, 60));

        JLabel welcomeLabel = new JLabel("Welcome Back");
        welcomeLabel.setFont(FONT_H2);
        welcomeLabel.setForeground(TEXT_PRIMARY);
        
        JLabel signInLabel = new JLabel("Sign in to your account");
        signInLabel.setFont(FONT_BODY);
        signInLabel.setForeground(TEXT_SECONDARY);

        JPanel formPanel = new JPanel(new GridLayout(0, 1, 15, 15));
        formPanel.setBackground(CARD_BG);
        formPanel.setBorder(new EmptyBorder(40, 0, 30, 0));

        // Username field
        JPanel userPanel = new JPanel(new BorderLayout(10, 5));
        userPanel.setBackground(CARD_BG);
        JLabel userLabel = new JLabel("Username");
        userLabel.setFont(FONT_BODY);
        userLabel.setForeground(TEXT_PRIMARY);
        loginUserField = createStyledTextField();
        userPanel.add(userLabel, BorderLayout.NORTH);
        userPanel.add(loginUserField, BorderLayout.CENTER);

        // Password field
        JPanel passPanel = new JPanel(new BorderLayout(10, 5));
        passPanel.setBackground(CARD_BG);
        JLabel passLabel = new JLabel("Password");
        passLabel.setFont(FONT_BODY);
        passLabel.setForeground(TEXT_PRIMARY);
        loginPassField = createStyledPasswordField();
        passPanel.add(passLabel, BorderLayout.NORTH);
        passPanel.add(loginPassField, BorderLayout.CENTER);

        // Buttons
        JButton loginBtn = createPrimaryButton("Sign In", e -> onLogin());
        JButton registerBtn = createSecondaryButton("Create Account", e -> showRegistrationDialog());

        formPanel.add(userPanel);
        formPanel.add(passPanel);
        formPanel.add(loginBtn);
        formPanel.add(registerBtn);

        // Support information
        JLabel supportLabel = new JLabel("<html><div style='text-align:center; color:#6b7280; font-size:12px;'>"
            + "Need help? Contact <a href='#'>support@testifyme.com</a>"
            + "</div></html>", SwingConstants.CENTER);
        supportLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        GridBagConstraints gbcRight = new GridBagConstraints();
        gbcRight.gridx = 0; gbcRight.gridy = 0;
        gbcRight.insets = new Insets(0, 0, 10, 0);
        rightPanel.add(welcomeLabel, gbcRight);
        
        gbcRight.gridy = 1;
        gbcRight.insets = new Insets(0, 0, 30, 0);
        rightPanel.add(signInLabel, gbcRight);
        
        gbcRight.gridy = 2;
        gbcRight.insets = new Insets(0, 0, 0, 0);
        rightPanel.add(formPanel, gbcRight);
        
        gbcRight.gridy = 3;
        gbcRight.insets = new Insets(30, 0, 0, 0);
        rightPanel.add(supportLabel, gbcRight);

        // Combine panels
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        splitPane.setDividerLocation(500);
        splitPane.setDividerSize(0);
        splitPane.setBorder(null);

        mainPanel.add(splitPane);
        return mainPanel;
    }

    private void showRegistrationDialog() {
        JTextField fullNameField = new JTextField(25);
        JTextField usernameField = new JTextField(25);
        JPasswordField passwordField = new JPasswordField(25);
        JPasswordField confirmField = new JPasswordField(25);

        JPanel panel = new JPanel(new GridLayout(0, 1, 8, 8));
        panel.add(new JLabel("Full Name:"));
        panel.add(fullNameField);
        panel.add(new JLabel("Username:"));
        panel.add(usernameField);
        panel.add(new JLabel("Password:"));
        panel.add(passwordField);
        panel.add(new JLabel("Confirm Password:"));
        panel.add(confirmField);

        int result = JOptionPane.showConfirmDialog(frame, panel, "Create Account", 
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        
        if (result == JOptionPane.OK_OPTION) {
            String fullName = fullNameField.getText().trim();
            String username = usernameField.getText().trim();
            String password = new String(passwordField.getPassword());
            String confirm = new String(confirmField.getPassword());

            if (fullName.isEmpty() || username.isEmpty() || password.isEmpty()) {
                showError("Please fill in all fields.");
                return;
            }

            if (!password.equals(confirm)) {
                showError("Passwords do not match.");
                return;
            }

            if (registerUser(username, password, fullName)) {
                showSuccess("Account created successfully. You can now sign in.");
                loginUserField.setText(username);
            }
        }
    }

    /* ------------------ Dashboard Panel ------------------ */
    private JPanel createDashboardPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);

        // Header
        panel.add(createHeader("Dashboard", "Overview and quick access"), BorderLayout.NORTH);

        // Content
        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(BACKGROUND);
        content.setBorder(new EmptyBorder(30, 40, 40, 40));

        
        JPanel statsPanel = new JPanel(new GridLayout(1, 3, 20, 20));
        statsPanel.setBackground(BACKGROUND);

        // User stats
        if (currentUser != null) {
            String statsSql = "SELECT " +
                "(SELECT COUNT(*) FROM quiz_results WHERE user_id=?) as attempts, " +
                "(SELECT AVG(percentage) FROM quiz_results WHERE user_id=?) as avg_score, " +
                "(SELECT MAX(percentage) FROM quiz_results WHERE user_id=?) as best_score";
            
            try (ResultSet rs = dbManager.executeQuery(statsSql, currentUser.id, currentUser.id, currentUser.id)) {
                if (rs.next()) {
                    int attempts = rs.getInt("attempts");
                    double avgScore = rs.getDouble("avg_score");
                    double bestScore = rs.getDouble("best_score");
                    
                    statsPanel.add(createStatCard("Total Attempts",
                        String.valueOf(attempts), "📊", PRIMARY));
                    statsPanel.add(createStatCard("Average Score",
                        String.format("%.1f%%", Double.isNaN(avgScore) ? 0 : avgScore), "📈", SUCCESS));
                    statsPanel.add(createStatCard("Best Score",
                        String.format("%.1f%%", Double.isNaN(bestScore) ? 0 : bestScore), "🏆", WARNING));
                }
            } catch (SQLException e) {
                statsPanel.add(createStatCard("Total Attempts", "0", "📊", PRIMARY));
                statsPanel.add(createStatCard("Average Score", "0%", "📈", SUCCESS));
                statsPanel.add(createStatCard("Best Score", "0%", "🏆", WARNING));
                showError("Error loading dashboard stats: " + e.getMessage());
            }
        } else {
            statsPanel.add(createStatCard("Total Attempts", "0", "📊", PRIMARY));
            statsPanel.add(createStatCard("Average Score", "0%", "📈", SUCCESS));
            statsPanel.add(createStatCard("Best Score", "0%", "🏆", WARNING));
        }

        content.add(statsPanel, BorderLayout.NORTH);

        
        JPanel actionsPanel = new JPanel(new GridLayout(2, 2, 20, 20));
        actionsPanel.setBackground(BACKGROUND);
        actionsPanel.setBorder(new EmptyBorder(30, 0, 0, 0));

        actionsPanel.add(createActionCard("Take Assessment", "Start a new quiz", "📝",
            PRIMARY, e -> showSubjectsPanel()));
        actionsPanel.add(createActionCard("View Leaderboard", "See top performers", "🏆",
            SUCCESS, e -> { refreshLeaderboardTable(); showLeaderboardPanel(); }));
        actionsPanel.add(createActionCard("My Profile", "View your progress", "👤",
            WARNING, e -> showProfile()));
        if (currentUser != null && currentUser.isAdmin) {
            actionsPanel.add(createActionCard("Admin Panel", "Manage system", "⚙️",
                ERROR, e -> showAdminPanel()));
        } else {
            actionsPanel.add(createActionCard("Recent Results", "View your history", "📋",
                SECONDARY, e -> showUserHistory()));
        }

        content.add(actionsPanel, BorderLayout.CENTER);
        panel.add(content, BorderLayout.CENTER);

        return panel;
    }

    private JPanel createStatCard(String title, String value, String icon, Color color) {
        JPanel card = new JPanel(new BorderLayout(15, 15));
        card.setBackground(CARD_BG);
        card.setBorder(new CompoundBorder(
            new LineBorder(new Color(229, 231, 235), 1),
            new EmptyBorder(20, 20, 20, 20)
        ));

        JLabel iconLabel = new JLabel(icon);
        iconLabel.setFont(new Font("Segoe UI", Font.PLAIN, 32));
        
        JPanel textPanel = new JPanel(new BorderLayout());
        textPanel.setBackground(CARD_BG);
        
        JLabel valueLabel = new JLabel(value);
        valueLabel.setFont(new Font("Segoe UI", Font.BOLD, 28));
        valueLabel.setForeground(color);
        
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(FONT_SMALL);
        titleLabel.setForeground(TEXT_SECONDARY);
        
        textPanel.add(valueLabel, BorderLayout.NORTH);
        textPanel.add(titleLabel, BorderLayout.CENTER);
        
        card.add(iconLabel, BorderLayout.WEST);
        card.add(textPanel, BorderLayout.CENTER);
        
        return card;
    }

    private JPanel createActionCard(String title, String description, String icon, Color color, ActionListener action) {
        JPanel card = new JPanel(new BorderLayout(15, 15));
        card.setBackground(CARD_BG);
        card.setBorder(new CompoundBorder(
            new LineBorder(new Color(229, 231, 235), 1),
            new EmptyBorder(25, 25, 25, 25)
        ));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        
        // Add hover effect
        card.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                card.setBackground(new Color(248, 250, 252));
            }
            public void mouseExited(MouseEvent e) {
                card.setBackground(CARD_BG);
            }
            public void mouseClicked(MouseEvent e) {
                action.actionPerformed(null);
            }
        });

        JLabel iconLabel = new JLabel(icon);
        iconLabel.setFont(new Font("Segoe UI", Font.PLAIN, 36));
        iconLabel.setForeground(color);
        
        JPanel textPanel = new JPanel(new BorderLayout());
        textPanel.setBackground(card.getBackground());
        
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(FONT_H3);
        titleLabel.setForeground(TEXT_PRIMARY);
        
        JLabel descLabel = new JLabel(description);
        descLabel.setFont(FONT_SMALL);
        descLabel.setForeground(TEXT_SECONDARY);
        
        textPanel.add(titleLabel, BorderLayout.NORTH);
        textPanel.add(descLabel, BorderLayout.CENTER);
        
        JLabel arrowLabel = new JLabel("→");
        arrowLabel.setFont(FONT_H2);
        arrowLabel.setForeground(TEXT_SECONDARY);
        
        card.add(iconLabel, BorderLayout.WEST);
        card.add(textPanel, BorderLayout.CENTER);
        card.add(arrowLabel, BorderLayout.EAST);
        
        return card;
    }

    /* ------------------ Subjects Panel ------------------ */
    private JPanel createSubjectsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.add(createHeader("Assessment Catalog", "Choose a subject to begin"), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(BACKGROUND);
        content.setBorder(new EmptyBorder(30, 40, 40, 40));

        subjectsGridPanel = new JPanel(new GridLayout(0, 2, 20, 20));
        subjectsGridPanel.setBackground(BACKGROUND);

        refreshSubjectsGrid();

        JScrollPane scrollPane = new JScrollPane(subjectsGridPanel);
        scrollPane.setBorder(null);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        content.add(scrollPane, BorderLayout.CENTER);

        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private void refreshSubjectsGrid() {
        if (subjectsGridPanel == null) return;
        subjectsGridPanel.removeAll();

        for (Subject subject : subjects) {
            JPanel card = new JPanel(new BorderLayout(15, 15));
            card.setBackground(CARD_BG);
            card.setBorder(new CompoundBorder(
                new LineBorder(new Color(229, 231, 235), 1),
                new EmptyBorder(25, 25, 25, 25)
            ));
            card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            // Add hover effect
            card.addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) {
                    card.setBackground(new Color(248, 250, 252));
                }
                public void mouseExited(MouseEvent e) {
                    card.setBackground(CARD_BG);
                }
                public void mouseClicked(MouseEvent e) {
                    startQuizForSubject(subject);
                }
            });

            // Icon and category
            JPanel topPanel = new JPanel(new BorderLayout());
            topPanel.setBackground(card.getBackground());
            
            JLabel iconLabel = new JLabel(getSubjectIcon(subject.category));
            iconLabel.setFont(new Font("Segoe UI", Font.PLAIN, 32));
            iconLabel.setForeground(PRIMARY);
            
            JLabel categoryLabel = new JLabel(subject.category);
            categoryLabel.setFont(FONT_SMALL);
            categoryLabel.setForeground(TEXT_SECONDARY);
            categoryLabel.setBorder(new EmptyBorder(0, 15, 0, 0));
            
            topPanel.add(iconLabel, BorderLayout.WEST);
            topPanel.add(categoryLabel, BorderLayout.CENTER);

            // Subject info
            JLabel nameLabel = new JLabel(subject.name);
            nameLabel.setFont(FONT_H3);
            nameLabel.setForeground(TEXT_PRIMARY);

            JTextArea descArea = new JTextArea(subject.description);
            descArea.setFont(FONT_BODY);
            descArea.setForeground(TEXT_SECONDARY);
            descArea.setLineWrap(true);
            descArea.setWrapStyleWord(true);
            descArea.setEditable(false);
            descArea.setOpaque(false);
            descArea.setBorder(new EmptyBorder(5, 0, 0, 0));

            // Start button
            JButton startBtn = createPrimaryButton("Start Assessment", e -> startQuizForSubject(subject));
            startBtn.setPreferredSize(new Dimension(120, 35));

            JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            bottomPanel.setBackground(card.getBackground());
            bottomPanel.add(startBtn);

            // Layout
            JPanel contentPanel = new JPanel(new BorderLayout(10, 10));
            contentPanel.setBackground(card.getBackground());
            contentPanel.add(topPanel, BorderLayout.NORTH);
            contentPanel.add(nameLabel, BorderLayout.CENTER);
            contentPanel.add(descArea, BorderLayout.SOUTH);

            card.add(contentPanel, BorderLayout.CENTER);
            card.add(bottomPanel, BorderLayout.SOUTH);

            subjectsGridPanel.add(card);
        }

        subjectsGridPanel.revalidate();
        subjectsGridPanel.repaint();
    }

    private String getSubjectIcon(String category) {
        switch (category.toUpperCase()) {
            case "STEM": return "🔬";
            case "HUMANITIES": return "📚";
            case "BUSINESS": return "💼";
            case "GK": return "💻";
            default: return "📝";
        }
    }

    /* ------------------ Navigation Methods ------------------ */
    private void showDashboard() {
        root.remove(dashboardPanel);
        dashboardPanel = createDashboardPanel();
        root.add(dashboardPanel, DASH);
        cards.show(root, DASH);
    }

    private void showSubjectsPanel() {
        root.remove(subjectsPanel);
        subjectsPanel = createSubjectsPanel();
        root.add(subjectsPanel, SUBJECTS);
        cards.show(root, SUBJECTS);
    }

    private void showLeaderboardPanel() {
        root.remove(leaderboardPanel);
        leaderboardPanel = createLeaderboardPanel();
        root.add(leaderboardPanel, LEADERBOARD);
        cards.show(root, LEADERBOARD);
    }

    private void showAdminPanel() {
        root.remove(adminPanel);
        adminPanel = createAdminPanel();
        root.add(adminPanel, ADMIN);
        cards.show(root, ADMIN);
    }

    /* ------------------ Quiz Panel ------------------ */
    private JPanel createQuizPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);

        panel.add(createHeader("Assessment in Progress", "Complete all questions"), BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(BACKGROUND);
        center.setBorder(new EmptyBorder(30, 40, 40, 40));

        JPanel statsPanel = new JPanel(new BorderLayout());
        statsPanel.setBackground(CARD_BG);
        statsPanel.setBorder(new CompoundBorder(
            new LineBorder(new Color(229, 231, 235), 1),
            new EmptyBorder(20, 25, 20, 25)
        ));

        quizSubjectLabel = new JLabel("Subject: Loading...");
        quizSubjectLabel.setFont(FONT_H3);
        quizSubjectLabel.setForeground(TEXT_PRIMARY);

        JPanel statsRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 25, 0));
        statsRight.setOpaque(false);

        quizProgressLabel = new JLabel("Question 1 of 10");
        quizProgressLabel.setFont(FONT_BODY);
        quizProgressLabel.setForeground(TEXT_SECONDARY);



        quizTimerLabel = new JLabel("30s");
        quizTimerLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        quizTimerLabel.setForeground(ERROR);
        quizTimerLabel.setBorder(new CompoundBorder(
            new LineBorder(ERROR, 1, true),
            new EmptyBorder(5, 10, 5, 10)
        ));

        statsRight.add(quizProgressLabel);
        statsRight.add(quizTimerLabel);

        statsPanel.add(quizSubjectLabel, BorderLayout.WEST);
        statsPanel.add(statsRight, BorderLayout.EAST);

        center.add(statsPanel, BorderLayout.NORTH);

        // Question area
        JPanel questionPanel = new JPanel(new BorderLayout(20, 20));
        questionPanel.setBackground(BACKGROUND);
        questionPanel.setBorder(new EmptyBorder(30, 0, 0, 0));

        questionLabel = new JLabel("<html><div style='width:800px; font-size:16px; line-height:1.6;'>Question will appear here</div></html>");
        questionLabel.setFont(FONT_BODY);
        questionLabel.setForeground(TEXT_PRIMARY);

        JPanel optionsPanel = new JPanel(new GridLayout(4, 1, 12, 12));
        optionsPanel.setBackground(BACKGROUND);
        optionGroup = new ButtonGroup();

        for (int i = 0; i < 4; i++) {
            JPanel optionCard = new JPanel(new BorderLayout());
            optionCard.setBackground(CARD_BG);
            optionCard.setBorder(new CompoundBorder(
                new LineBorder(new Color(229, 231, 235), 1),
                new EmptyBorder(15, 20, 15, 20)
            ));
            optionCard.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            JRadioButton rb = new JRadioButton();
            rb.setBackground(CARD_BG);
            rb.setFont(FONT_BODY);
            optionButtons[i] = rb;
            optionGroup.add(rb);


            final int index = i;
            optionCard.addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    rb.setSelected(true);
                }
                public void mouseEntered(MouseEvent e) {
                    optionCard.setBackground(new Color(248, 250, 252));
                }
                public void mouseExited(MouseEvent e) {
                    optionCard.setBackground(CARD_BG);
                }
            });

            optionCard.add(rb, BorderLayout.CENTER);
            optionsPanel.add(optionCard);
        }

        // Navigation
        JPanel navPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 0));
        navPanel.setBackground(BACKGROUND);
        navPanel.setBorder(new EmptyBorder(30, 0, 0, 0));


        prevBtn = createSecondaryButton("← Previous", e -> onPrevQuestion());
        nextBtn = createPrimaryButton("Next →", e -> onNextQuestion());
        submitBtn = createSuccessButton("Submit Assessment", e -> onSubmitQuiz());
        submitBtn.setVisible(false);

        navPanel.add(prevBtn);
        navPanel.add(nextBtn);
        navPanel.add(submitBtn);

        questionPanel.add(questionLabel, BorderLayout.NORTH);
        questionPanel.add(optionsPanel, BorderLayout.CENTER);
        questionPanel.add(navPanel, BorderLayout.SOUTH);

        center.add(questionPanel, BorderLayout.CENTER);
        panel.add(center, BorderLayout.CENTER);

        return panel;
    }

    private void startQuizForSubject(Subject subject) {
        currentQuizSubject = subject;
        quizQuestions.clear();
        answersMap.clear();
        currentIndex = 0;
        score = 0;

        try {
            List<DatabaseManager.Question> dbQuestions = dbManager.getQuizQuestions(subject.id, 15);
            for (DatabaseManager.Question q : dbQuestions) {
                quizQuestions.add(new Question(q.id, q.subjectId, q.question, q.optionA, q.optionB, q.optionC, q.optionD, q.correctAnswer, q.explanation));
            }
        } catch (SQLException ex) {
            showError("Failed to load assessment questions: " + ex.getMessage());
            return;
        }

        if (quizQuestions.isEmpty()) {
            showError("No questions available for this subject. Please contact administrator.");
            return;
        }

        // Update quiz panel
        root.remove(quizPanel);
        quizPanel = createQuizPanel();
        root.add(quizPanel, QUIZ);
        
        
        quizSubjectLabel.setText("Subject: " + subject.name);
        quizProgressLabel.setText("Question 1 of " + quizQuestions.size());
        submitBtn.setVisible(false);
        showQuestion(0);

        cards.show(root, QUIZ);
    }

    private void showQuestion(int index) {
        if (index < 0 || index >= quizQuestions.size()) return;
        currentIndex = index;
        Question q = quizQuestions.get(index);

        
        questionLabel.setText(String.format("<html><div style='width:800px; font-size:16px; line-height:1.6;'>"
            + "<b>Question %d:</b><br>%s</div></html>", index + 1, escapeHtml(q.question)));

        
        String[] options = {q.optionA, q.optionB, q.optionC, q.optionD};
        for (int i = 0; i < 4; i++) {
            optionButtons[i].setText("<html><div style='width:700px;'>" +
                (char)('A' + i) + ") " + escapeHtml(options[i]) + "</div></html>");
        }

        
        optionGroup.clearSelection();
        String prev = answersMap.get(q.id);
        if (prev != null) {
            int si = "ABCD".indexOf(prev);
            if (si >= 0) optionButtons[si].setSelected(true);
        }

       
        prevBtn.setEnabled(index > 0);
        nextBtn.setEnabled(index < quizQuestions.size() - 1);
        submitBtn.setVisible(index == quizQuestions.size() - 1);

        quizProgressLabel.setText(String.format("Question %d of %d", index + 1, quizQuestions.size()));

        resetTimer();
    }

    private void resetTimer() {
        stopTimer();
        timeLeft = secondsPerQuestion;
        updateTimerDisplay();
        
        swingTimer = new javax.swing.Timer(1000, e -> {
            timeLeft--;
            updateTimerDisplay();
            if (timeLeft <= 0) {
                stopTimer();
                recordCurrentSelection();
                if (currentIndex < quizQuestions.size() - 1) {
                    showQuestion(currentIndex + 1);
                } else {
                    onSubmitQuiz();
                }
            }
        });
        swingTimer.start();
    }

    private void updateTimerDisplay() {
        quizTimerLabel.setText(timeLeft + "s");
        if (timeLeft <= 10) {
            quizTimerLabel.setForeground(ERROR);
        } else if (timeLeft <= 20) {
            quizTimerLabel.setForeground(WARNING);
        } else {
            quizTimerLabel.setForeground(SUCCESS);
        }
    }

    private void stopTimer() {
        if (swingTimer != null && swingTimer.isRunning()) {
            swingTimer.stop();
        }
    }

    private void recordCurrentSelection() {
        if (currentIndex >= quizQuestions.size()) return;
        Question q = quizQuestions.get(currentIndex);
        String selected = getSelectedOption();
        if (selected != null) {
            answersMap.put(q.id, selected);
        }
    }

    private String getSelectedOption() {
        for (int i = 0; i < 4; i++) {
            if (optionButtons[i].isSelected()) {
                return String.valueOf((char)('A' + i));
            }
        }
        return null;
    }

    private void onPrevQuestion() {
        recordCurrentSelection();
        showQuestion(currentIndex - 1);
    }

    private void onNextQuestion() {
        recordCurrentSelection();
        showQuestion(currentIndex + 1);
    }

    private void onSubmitQuiz() {
        stopTimer();
        recordCurrentSelection();

        // Score calculation
        score = 0;
        for (Question q : quizQuestions) {
            String userAnswer = answersMap.get(q.id);
            if (userAnswer != null && userAnswer.equals(q.correctAnswer)) {
                score++;
            }
        }

        // Save result
        if (currentUser != null && currentQuizSubject != null) {
            int timeTaken = secondsPerQuestion * quizQuestions.size() - timeLeft;
            saveQuizResult(currentUser.id, currentQuizSubject.id, score, quizQuestions.size(), Math.max(timeTaken, 0));
        }

        
        double percentage = quizQuestions.size() == 0 ? 0 : (score * 100.0 / quizQuestions.size());
        String message = String.format(
            "<html><div style='text-align:center;'>" +
            "<h3>Assessment Submitted Successfully!</h3>" +
            "<p style='font-size:16px; margin:10px 0;'>Your Score: <b>%d/%d</b></p>" +
            "<p style='font-size:14px; color:#666;'>Percentage: <b>%.1f%%</b></p>" +
            "</div></html>",
            score, quizQuestions.size(), percentage
        );
        
        JOptionPane.showMessageDialog(frame, message, "Results", JOptionPane.INFORMATION_MESSAGE);

        
        showAnswerReview();
        
        
        showResults(score, quizQuestions.size());
    }
    
    /* ------------------ Results Panel ------------------ */
    private JPanel createResultsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.add(createHeader("Assessment Results", "Your performance summary"), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(BACKGROUND);
        content.setBorder(new EmptyBorder(50, 40, 50, 40));

        resultsSummaryLabel = new JLabel("", SwingConstants.CENTER);
        resultsSummaryLabel.setFont(FONT_BODY);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 0));
        buttonPanel.setBackground(BACKGROUND);
        
        JButton dashboardBtn = createPrimaryButton("Back to Dashboard", e -> showDashboard());
        JButton reviewBtn = createSecondaryButton("Review Answers", e -> showAnswerReview());
        JButton newQuizBtn = createSuccessButton("New Assessment", e -> showSubjectsPanel());

        buttonPanel.add(dashboardBtn);
        buttonPanel.add(reviewBtn);
        buttonPanel.add(newQuizBtn);

        content.add(resultsSummaryLabel, BorderLayout.CENTER);
        content.add(buttonPanel, BorderLayout.SOUTH);

        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private void showResults(int score, int total) {
        double percentage = total == 0 ? 0 : (score * 100.0 / total);
        
        String performance;
        Color color;
        String emoji;
        
        if (percentage >= 90) {
            performance = "Outstanding Performance! 🎉";
            color = SUCCESS;
            emoji = "🏆";
        } else if (percentage >= 75) {
            performance = "Excellent Work! 👍";
            color = new Color(34, 197, 94);
            emoji = "⭐";
        } else if (percentage >= 60) {
            performance = "Good Performance 💪";
            color = new Color(234, 179, 8);
            emoji = "✅";
        } else if (percentage >= 40) {
            performance = "Fair Effort 📚";
            color = WARNING;
            emoji = "📖";
        } else {
            performance = "Needs Improvement 🔍";
            color = ERROR;
            emoji = "🎯";
        }

        String html = "<html><div style='text-align:center; max-width:600px; margin:0 auto;'>" +
            "<div style='font-size:48px; margin-bottom:20px;'>" + emoji + "</div>" +
            "<h1 style='color:" + toHex(TEXT_PRIMARY) + "; font-size:32px; margin-bottom:10px;'>Assessment Complete</h1>" +
            "<h2 style='color:" + toHex(color) + "; font-size:24px; margin-bottom:30px;'>" + performance + "</h2>" +
            "<div style='background:" + toHex(CARD_BG) + "; border-radius:12px; padding:30px; margin:20px 0; border:1px solid #e5e7eb;'>" +
            "<div style='font-size:18px; color:" + toHex(TEXT_SECONDARY) + "; margin-bottom:10px;'>Your Score</div>" +
            "<div style='font-size:42px; font-weight:bold; color:" + toHex(color) + "; margin-bottom:5px;'>" + score + "/" + total + "</div>" +
            "<div style='font-size:16px; color:" + toHex(TEXT_SECONDARY) + ";'>" + String.format("%.1f", percentage) + "%</div>" +
            "</div>" +
            "<p style='color:" + toHex(TEXT_SECONDARY) + "; font-size:14px;'>Results have been saved to your profile.</p>" +
            "</div></html>";

        resultsSummaryLabel.setText(html);
        
        // Update results panel
        root.remove(resultsPanel);
        resultsPanel = createResultsPanel();
        root.add(resultsPanel, RESULTS);
        cards.show(root, RESULTS);
    }

    private void showAnswerReview() {
        StringBuilder review = new StringBuilder("<html><div style='max-width:800px; padding:20px; font-family:Segoe UI;'>");
        review.append("<h2 style='color:").append(toHex(TEXT_PRIMARY)).append("; margin-bottom:20px;'>Answer Review</h2>");
        
        int correctCount = 0;
        
        for (int i = 0; i < quizQuestions.size(); i++) {
            Question q = quizQuestions.get(i);
            String userAnswer = answersMap.get(q.id);
            boolean correct = userAnswer != null && userAnswer.equalsIgnoreCase(q.correctAnswer);
            
            if (correct) correctCount++;
            
            review.append("<div style='margin-bottom:25px; padding:20px; border-left:6px solid ")
                .append(correct ? toHex(SUCCESS) : toHex(ERROR))
                .append("; background:").append(toHex(CARD_BG)).append("; border-radius:8px; box-shadow:0 2px 4px rgba(0,0,0,0.1);'>");
            
            
            review.append("<div style='display:flex; justify-content:between; align-items:center; margin-bottom:10px;'>")
                .append("<h3 style='margin:0; color:").append(toHex(TEXT_PRIMARY)).append(";'>")
                .append("Question ").append(i + 1).append("</h3>")
                .append("<span style='background:").append(correct ? toHex(SUCCESS) : toHex(ERROR))
                .append("; color:white; padding:4px 12px; border-radius:20px; font-size:12px; font-weight:bold;'>")
                .append(correct ? "✓ CORRECT" : "✗ WRONG")
                .append("</span></div>");
            
            
            review.append("<p style='margin:0 0 15px 0; color:").append(toHex(TEXT_PRIMARY)).append("; font-size:14px; line-height:1.5;'>")
                .append(escapeHtml(q.question)).append("</p>");
            
            
            review.append("<p style='margin:8px 0; color:").append(correct ? toHex(SUCCESS) : toHex(ERROR)).append("; font-weight:bold;'>")
                .append("Your answer: ").append(userAnswer != null ? userAnswer : "Not answered")
                .append("</p>");
            
            
            review.append("<p style='margin:8px 0; color:").append(toHex(SUCCESS)).append("; font-weight:bold;'>")
                .append("Correct answer: ").append(q.correctAnswer)
                .append("</p>");
            
            
            if (q.explanation != null && !q.explanation.trim().isEmpty()) {
                review.append("<div style='margin-top:10px; padding:10px; background:#f8f9fa; border-radius:4px;'>")
                    .append("<p style='margin:0; color:").append(toHex(TEXT_SECONDARY)).append("; font-style:italic; font-size:13px;'>")
                    .append("<strong>Explanation:</strong> ").append(escapeHtml(q.explanation))
                    .append("</p></div>");
            }
            review.append("</div>");
        }
        
        
        review.insert(review.indexOf("</h2>") + 5,
            "<div style='background:" + toHex(BACKGROUND) + "; padding:15px; border-radius:8px; margin-bottom:20px; border:1px solid #e5e7eb;'>" +
            "<p style='margin:5px 0; color:" + toHex(TEXT_PRIMARY) + ";'><strong>Summary:</strong> " + correctCount + " out of " + quizQuestions.size() + " correct (" +
            String.format("%.1f%%", (correctCount * 100.0 / quizQuestions.size())) + ")</p>" +
            "</div>");
        
        review.append("</div></html>");

        JTextPane reviewPane = new JTextPane();
        reviewPane.setContentType("text/html");
        reviewPane.setText(review.toString());
        reviewPane.setEditable(false);
        
        JScrollPane scrollPane = new JScrollPane(reviewPane);
        scrollPane.setPreferredSize(new Dimension(700, 500));
        
        JOptionPane.showMessageDialog(frame, scrollPane, "Answer Review - See Your Mistakes", JOptionPane.INFORMATION_MESSAGE);
    }
    
    /* ------------------ Leaderboard Panel ------------------ */
    private JPanel createLeaderboardPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.add(createHeader("Leaderboard", "Top performers across all assessments"), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(BACKGROUND);
        content.setBorder(new EmptyBorder(30, 40, 40, 40));

        leaderboardModel = new DefaultTableModel(new String[]{"Rank", "Player", "Subject", "Score", "Accuracy", "Date"}, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
            public Class<?> getColumnClass(int column) {
                return column == 0 ? String.class : String.class;
            }
        };

        JTable table = new JTable(leaderboardModel);
        styleTable(table);
        
       
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel label = (JLabel) super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
                label.setBackground(PRIMARY);
                label.setForeground(Color.WHITE);
                label.setFont(FONT_BUTTON);
                label.setBorder(BorderFactory.createEmptyBorder(10, 8, 10, 8));
                return label;
            }
        });

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(new CompoundBorder(
            new LineBorder(new Color(229, 231, 235), 1),
            new EmptyBorder(0, 0, 0, 0)
        ));
        scrollPane.getViewport().setBackground(CARD_BG);

        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controlPanel.setBackground(BACKGROUND);
        JButton refreshBtn = createPrimaryButton("Refresh", e -> refreshLeaderboardTable());
        controlPanel.add(refreshBtn);

        content.add(controlPanel, BorderLayout.NORTH);
        content.add(scrollPane, BorderLayout.CENTER);
        panel.add(content, BorderLayout.CENTER);

        refreshLeaderboardTable();
        return panel;
    }

    private void refreshLeaderboardTable() {
        if (leaderboardModel == null) return;
        leaderboardModel.setRowCount(0);
        
        String sql = "SELECT u.username, s.name as subject, r.score, r.total_questions, r.percentage, r.completed_at " +
                     "FROM quiz_results r " +
                     "JOIN users u ON r.user_id = u.id " +
                     "JOIN subjects s ON r.subject_id = s.id " +
                     "ORDER BY r.percentage DESC, r.score DESC, r.completed_at DESC " +
                     "LIMIT 50";
        
        try (ResultSet rs = dbManager.executeQuery(sql)) {
            int rank = 1;
            while (rs.next()) {
                String user = rs.getString("username");
                String subject = rs.getString("subject");
                int score = rs.getInt("score");
                int total = rs.getInt("total_questions");
                double percentage = rs.getDouble("percentage");
                String date = rs.getString("completed_at");
                
                
                if (date != null && date.length() >= 16) {
                    date = date.substring(0, 16).replace("T", " at ");
                }
                
                
                String rankDisplay = rank + getRankMedal(rank);
                
                leaderboardModel.addRow(new Object[]{
                    rankDisplay,
                    user,
                    subject,
                    score + " / " + total,
                    String.format("%.1f%%", percentage),
                    date
                });
                rank++;
            }
            
            
            if (rank == 1) {
                leaderboardModel.addRow(new Object[]{
                    "1", "No assessments taken", "Take some quizzes first!", "0/0", "0%", "N/A"
                });
            }
        } catch (SQLException ex) {
            showError("Failed to load leaderboard: " + ex.getMessage());
            leaderboardModel.addRow(new Object[]{
                "1", "Error loading data", "Check database connection", "0/0", "0%", "N/A"
            });
        }
    }

    //for rank show
    private String getRankMedal(int rank) {
        switch (rank) {
            case 1: return " [1st]";
            case 2: return " [2nd]";
            case 3: return " [3rd]";
            default: return "";
        }
    }

    /* ------------------ Admin Panel ------------------ */
    private JPanel createAdminPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.add(createHeader("Administration", "Manage system content and users"), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(FONT_BUTTON);
        tabs.setBackground(BACKGROUND);
        
        tabs.addTab("📚 Subjects", createAdminSubjectsPanel());
        tabs.addTab("❓ Questions", createAdminQuestionsPanel());
        tabs.addTab("👥 Users", createAdminUsersPanel());
        tabs.addTab("📊 Analytics", createAdminAnalyticsPanel());

        panel.add(tabs, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createAdminSubjectsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        adminSubjectsModel = new DefaultTableModel(new String[]{"ID", "Name", "Description", "Category", "Questions"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        adminSubjectsTable = new JTable(adminSubjectsModel);
        styleTable(adminSubjectsTable);
        JScrollPane scrollPane = new JScrollPane(adminSubjectsTable);

        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        controlPanel.setBackground(BACKGROUND);
        
        JButton addBtn = createSuccessButton("Add Subject", e -> showAddSubjectDialog());
        JButton editBtn = createPrimaryButton("Edit Subject", e -> showEditSubjectDialog());
        JButton deleteBtn = createDangerButton("Delete Subject", e -> deleteSelectedSubject());
        JButton refreshBtn = createSecondaryButton("Refresh", e -> refreshAdminSubjectsTable());

        controlPanel.add(addBtn);
        controlPanel.add(editBtn);
        controlPanel.add(deleteBtn);
        controlPanel.add(refreshBtn);

        panel.add(controlPanel, BorderLayout.NORTH);
        panel.add(scrollPane, BorderLayout.CENTER);

        refreshAdminSubjectsTable();
        return panel;
    }

    private JPanel createAdminQuestionsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        adminQuestionsModel = new DefaultTableModel(new String[]{"ID", "Subject", "Question", "Correct Answer"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        adminQuestionsTable = new JTable(adminQuestionsModel);
        styleTable(adminQuestionsTable);
        JScrollPane scrollPane = new JScrollPane(adminQuestionsTable);

        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        controlPanel.setBackground(BACKGROUND);
        
        JButton addBtn = createSuccessButton("Add Question", e -> showAddQuestionDialog());
        JButton editBtn = createPrimaryButton("Edit Question", e -> showEditQuestionDialog());
        JButton deleteBtn = createDangerButton("Delete Question", e -> deleteSelectedQuestion());
        JButton refreshBtn = createSecondaryButton("Refresh", e -> refreshQuestionsTable());

        controlPanel.add(addBtn);
        controlPanel.add(editBtn);
        controlPanel.add(deleteBtn);
        controlPanel.add(refreshBtn);

        panel.add(controlPanel, BorderLayout.NORTH);
        panel.add(scrollPane, BorderLayout.CENTER);

        refreshQuestionsTable();
        return panel;
    }

    private JPanel createAdminUsersPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        adminUsersModel = new DefaultTableModel(new String[]{"ID", "Username", "Full Name", "Admin", "Created"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        adminUsersTable = new JTable(adminUsersModel);
        styleTable(adminUsersTable);
        JScrollPane scrollPane = new JScrollPane(adminUsersTable);

        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        controlPanel.setBackground(BACKGROUND);
        JButton refreshBtn = createPrimaryButton("Refresh", e -> refreshAdminUsersTable());
        controlPanel.add(refreshBtn);

        panel.add(controlPanel, BorderLayout.NORTH);
        panel.add(scrollPane, BorderLayout.CENTER);

        refreshAdminUsersTable();
        return panel;
    }

    private JPanel createAdminAnalyticsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BACKGROUND);
        panel.setBorder(new EmptyBorder(20, 20, 20, 20));

        String analyticsSql = "SELECT " +
            "(SELECT COUNT(*) FROM users) as total_users, " +
            "(SELECT COUNT(*) FROM subjects) as total_subjects, " +
            "(SELECT COUNT(*) FROM questions) as total_questions, " +
            "(SELECT COUNT(*) FROM quiz_results) as total_attempts, " +
            "(SELECT AVG(percentage) FROM quiz_results) as avg_performance";
        
        try (ResultSet rs = dbManager.executeQuery(analyticsSql)) {
            if (rs.next()) {
                JPanel statsPanel = new JPanel(new GridLayout(2, 3, 15, 15));
                statsPanel.setBackground(BACKGROUND);
                
                statsPanel.add(createStatCard("Total Users",
                    String.valueOf(rs.getInt("total_users")), "👥", PRIMARY));
                statsPanel.add(createStatCard("Total Subjects",
                    String.valueOf(rs.getInt("total_subjects")), "📚", SUCCESS));
                statsPanel.add(createStatCard("Total Questions",
                    String.valueOf(rs.getInt("total_questions")), "❓", WARNING));
                statsPanel.add(createStatCard("Total Attempts",
                    String.valueOf(rs.getInt("total_attempts")), "📊", ERROR));
                statsPanel.add(createStatCard("Avg Performance",
                    String.format("%.1f%%", rs.getDouble("avg_performance")), "📈", new Color(147, 51, 234)));
                
                panel.add(statsPanel, BorderLayout.NORTH);
            }
        } catch (SQLException e) {
            JLabel errorLabel = new JLabel("Failed to load analytics: " + e.getMessage());
            errorLabel.setForeground(ERROR);
            panel.add(errorLabel, BorderLayout.CENTER);
            showError("Error loading analytics: " + e.getMessage());
        }

        return panel;
    }

    private void refreshAdminSubjectsTable() {
        if (adminSubjectsModel == null) return;
        adminSubjectsModel.setRowCount(0);
        
        String sql = "SELECT s.id, s.name, s.description, s.category, " +
                     "(SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id) as question_count " +
                     "FROM subjects s ORDER BY s.name";
        
        try (ResultSet rs = dbManager.executeQuery(sql)) {
            while (rs.next()) {
                adminSubjectsModel.addRow(new Object[]{
                    rs.getInt("id"),
                    rs.getString("name"),
                    rs.getString("description"),
                    rs.getString("category"),
                    rs.getInt("question_count")
                });
            }
        } catch (SQLException ex) {
            showError("Failed to load subjects: " + ex.getMessage());
        }
    }

    private void refreshQuestionsTable() {
        if (adminQuestionsModel == null) return;
        adminQuestionsModel.setRowCount(0);
        
        String sql = "SELECT q.id, s.name, q.question, q.correct_answer " +
                     "FROM questions q JOIN subjects s ON q.subject_id = s.id " +
                     "ORDER BY s.name, q.id";
        
        try (ResultSet rs = dbManager.executeQuery(sql)) {
            while (rs.next()) {
                String question = rs.getString("question");
                if (question.length() > 80) {
                    question = question.substring(0, 80) + "...";
                }
                adminQuestionsModel.addRow(new Object[]{
                    rs.getInt("id"),
                    rs.getString("name"),
                    question,
                    rs.getString("correct_answer")
                });
            }
        } catch (SQLException ex) {
            showError("Failed to load questions: " + ex.getMessage());
        }
    }

    private void refreshAdminUsersTable() {
        if (adminUsersModel == null) return;
        adminUsersModel.setRowCount(0);
        
        String sql = "SELECT id, username, full_name, is_admin, created_at FROM users ORDER BY created_at DESC";
        
        try (ResultSet rs = dbManager.executeQuery(sql)) {
            while (rs.next()) {
                String createdAt = rs.getString("created_at");
                if (createdAt != null && createdAt.length() >= 10) {
                    createdAt = createdAt.substring(0, 10);
                }
                adminUsersModel.addRow(new Object[]{
                    rs.getInt("id"),
                    rs.getString("username"),
                    rs.getString("full_name"),
                    rs.getInt("is_admin") == 1 ? "Yes" : "No",
                    createdAt
                });
            }
        } catch (SQLException ex) {
            showError("Failed to load users: " + ex.getMessage());
        }
    }

    private void showAddSubjectDialog() {
        if (subjects.isEmpty()) {
            showError("No subjects available. Please add a subject first.");
            return;
        }
        
        JTextField nameField = new JTextField(25);
        JTextArea descArea = new JTextArea(4, 25);
        JScrollPane descScroll = new JScrollPane(descArea);
        JComboBox<String> categoryCombo = new JComboBox<>(new String[]{"STEM", "Humanities", "Business", "GK", "Other"});

        JPanel panel = new JPanel(new GridLayout(0, 1, 8, 8));
        panel.add(new JLabel("Subject Name:"));
        panel.add(nameField);
        panel.add(new JLabel("Description:"));
        panel.add(descScroll);
        panel.add(new JLabel("Category:"));
        panel.add(categoryCombo);

        int result = JOptionPane.showConfirmDialog(frame, panel, "Add New Subject",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        
        if (result == JOptionPane.OK_OPTION) {
            String name = nameField.getText().trim();
            String desc = descArea.getText().trim();
            String category = (String) categoryCombo.getSelectedItem();
            
            if (name.isEmpty()) {
                showError("Subject name is required.");
                return;
            }
            
            try {
                addSubject(name, desc, category);
                refreshAdminSubjectsTable();
                loadSubjects();
                showSuccess("Subject added successfully.");
            } catch (SQLException ex) {
                showError("Failed to add subject: " + ex.getMessage());
            }
        }
    }

    private void showEditSubjectDialog() {
        int row = adminSubjectsTable.getSelectedRow();
        if (row == -1) {
            showError("Please select a subject to edit.");
            return;
        }
        
        int id = (int) adminSubjectsModel.getValueAt(row, 0);
        String oldName = (String) adminSubjectsModel.getValueAt(row, 1);
        String oldDesc = (String) adminSubjectsModel.getValueAt(row, 2);
        String oldCategory = (String) adminSubjectsModel.getValueAt(row, 3);

        JTextField nameField = new JTextField(oldName, 25);
        JTextArea descArea = new JTextArea(oldDesc, 4, 25);
        JScrollPane descScroll = new JScrollPane(descArea);
        JComboBox<String> categoryCombo = new JComboBox<>(new String[]{"STEM", "Humanities", "Business", "GK", "Other"});
        categoryCombo.setSelectedItem(oldCategory);

        JPanel panel = new JPanel(new GridLayout(0, 1, 8, 8));
        panel.add(new JLabel("Subject Name:"));
        panel.add(nameField);
        panel.add(new JLabel("Description:"));
        panel.add(descScroll);
        panel.add(new JLabel("Category:"));
        panel.add(categoryCombo);

        int result = JOptionPane.showConfirmDialog(frame, panel, "Edit Subject",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        
        if (result == JOptionPane.OK_OPTION) {
            try {
                editSubject(id, nameField.getText().trim(), descArea.getText().trim(),
                           (String) categoryCombo.getSelectedItem());
                refreshAdminSubjectsTable();
                loadSubjects();
                showSuccess("Subject updated successfully.");
            } catch (SQLException ex) {
                showError("Failed to update subject: " + ex.getMessage());
            }
        }
    }

    private void deleteSelectedSubject() {
        int row = adminSubjectsTable.getSelectedRow();
        if (row == -1) {
            showError("Please select a subject to delete.");
            return;
        }
        
        int id = (int) adminSubjectsModel.getValueAt(row, 0);
        String name = (String) adminSubjectsModel.getValueAt(row, 1);
        
        int result = JOptionPane.showConfirmDialog(frame,
            "Are you sure you want to delete the subject '" + name + "'? This will also delete all associated questions and cannot be undone.",
            "Confirm Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        
        if (result == JOptionPane.YES_OPTION) {
            try {
                deleteSubject(id);
                refreshAdminSubjectsTable();
                loadSubjects();
                showSuccess("Subject deleted successfully.");
            } catch (SQLException ex) {
                showError("Failed to delete subject: " + ex.getMessage());
            }
        }
    }


private void showAddQuestionDialog() {
    if (subjects.isEmpty()) {
        showError("No subjects available. Please add a subject first.");
        return;
    }
    
    JComboBox<String> subjectCombo = new JComboBox<>();
    for (Subject s : subjects) {
        subjectCombo.addItem(s.name);
    }
    
    JTextArea questionArea = new JTextArea(4, 45); 
    questionArea.setLineWrap(true);
    questionArea.setWrapStyleWord(true);
    JScrollPane questionScroll = new JScrollPane(questionArea);
    
    JTextField optionA = new JTextField(45);
    JTextField optionB = new JTextField(45);
    JTextField optionC = new JTextField(45);
    JTextField optionD = new JTextField(45);
    JComboBox<String> correctCombo = new JComboBox<>(new String[]{"A", "B", "C", "D"});
    
    JTextArea explanationArea = new JTextArea(4, 45); 
    explanationArea.setLineWrap(true);
    explanationArea.setWrapStyleWord(true);
    JScrollPane explanationScroll = new JScrollPane(explanationArea);

    JPanel panel = new JPanel(new GridLayout(0, 1, 6, 6));
    panel.add(new JLabel("Subject:"));
    panel.add(subjectCombo);
    panel.add(new JLabel("Question:"));
    panel.add(questionScroll);
    panel.add(new JLabel("Option A:"));
    panel.add(optionA);
    panel.add(new JLabel("Option B:"));
    panel.add(optionB);
    panel.add(new JLabel("Option C:"));
    panel.add(optionC);
    panel.add(new JLabel("Option D:"));
    panel.add(optionD);
    panel.add(new JLabel("Correct Answer:"));
    panel.add(correctCombo);
    panel.add(new JLabel("Explanation (optional):"));
    panel.add(explanationScroll);
    
    panel.setPreferredSize(new Dimension(600, 600));

    JScrollPane scrollWrapper = new JScrollPane(panel);
    scrollWrapper.setPreferredSize(new Dimension(650, 650)); 

    int result = JOptionPane.showConfirmDialog(frame, scrollWrapper, "Add New Question",
        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    
    if (result == JOptionPane.OK_OPTION) {
        int subjectId = subjects.get(subjectCombo.getSelectedIndex()).id;
        try {
            addQuestion(subjectId, questionArea.getText().trim(),
                        optionA.getText().trim(), optionB.getText().trim(),
                        optionC.getText().trim(), optionD.getText().trim(),
                        correctCombo.getSelectedItem().toString(),
                        explanationArea.getText().trim());
            refreshQuestionsTable();
            showSuccess("Question added successfully.");
        } catch (SQLException ex) {
            showError("Failed to add question: " + ex.getMessage());
        }
    }
}

private void showEditQuestionDialog() {
    int row = adminQuestionsTable.getSelectedRow();
    if (row == -1) {
        showError("Please select a question to edit.");
        return;
    }
    
    int questionId = (int) adminQuestionsModel.getValueAt(row, 0);
    
    String sql = "SELECT subject_id, question, option_a, option_b, option_c, option_d, correct_answer, explanation " +
                 "FROM questions WHERE id = ?";
    
    try (ResultSet rs = dbManager.executeQuery(sql, questionId)) {
        
        if (rs.next()) {
            int subjectId = rs.getInt("subject_id");
            String question = rs.getString("question");
            String optionA = rs.getString("option_a");
            String optionB = rs.getString("option_b");
            String optionC = rs.getString("option_c");
            String optionD = rs.getString("option_d");
            String correct = rs.getString("correct_answer");
            String explanation = rs.getString("explanation");

            JComboBox<String> subjectCombo = new JComboBox<>();
            int selectedIndex = 0;
            for (int i = 0; i < subjects.size(); i++) {
                Subject s = subjects.get(i);
                subjectCombo.addItem(s.name);
                if (s.id == subjectId) {
                    selectedIndex = i;
                }
            }
            subjectCombo.setSelectedIndex(selectedIndex);

            JTextArea questionArea = new JTextArea(question, 4, 45); 
            questionArea.setLineWrap(true);
            questionArea.setWrapStyleWord(true);
            JScrollPane questionScroll = new JScrollPane(questionArea);
            
            JTextField optAField = new JTextField(optionA, 45); 
            JTextField optBField = new JTextField(optionB, 45); 
            JTextField optCField = new JTextField(optionC, 45); 
            JTextField optDField = new JTextField(optionD, 45); 
            
            JComboBox<String> correctCombo = new JComboBox<>(new String[]{"A", "B", "C", "D"});
            correctCombo.setSelectedItem(correct);
            
            JTextArea explanationArea = new JTextArea(explanation, 4, 45); 
            explanationArea.setLineWrap(true);
            explanationArea.setWrapStyleWord(true);
            JScrollPane explanationScroll = new JScrollPane(explanationArea);

            JPanel panel = new JPanel(new GridLayout(0, 1, 6, 6));
            panel.add(new JLabel("Subject:"));
            panel.add(subjectCombo);
            panel.add(new JLabel("Question:"));
            panel.add(questionScroll);
            panel.add(new JLabel("Option A:"));
            panel.add(optAField);
            panel.add(new JLabel("Option B:"));
            panel.add(optBField);
            panel.add(new JLabel("Option C:"));
            panel.add(optCField);
            panel.add(new JLabel("Option D:"));
            panel.add(optDField);
            panel.add(new JLabel("Correct Answer:"));
            panel.add(correctCombo);
            panel.add(new JLabel("Explanation:"));
            panel.add(explanationScroll);
            
            panel.setPreferredSize(new Dimension(600, 600));

            JScrollPane scrollWrapper = new JScrollPane(panel);
            scrollWrapper.setPreferredSize(new Dimension(650, 650)); 

            int result = JOptionPane.showConfirmDialog(frame, scrollWrapper, "Edit Question",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            
            if (result == JOptionPane.OK_OPTION) {
                int newSubjectId = subjects.get(subjectCombo.getSelectedIndex()).id;
                editQuestion(questionId, newSubjectId, questionArea.getText().trim(),
                             optAField.getText().trim(), optBField.getText().trim(),
                             optCField.getText().trim(), optDField.getText().trim(),
                             correctCombo.getSelectedItem().toString(),
                             explanationArea.getText().trim());
                refreshQuestionsTable();
                showSuccess("Question updated successfully.");
            }
        }
    } catch (SQLException ex) {
        showError("Failed to edit question: " + ex.getMessage());
    }
}
    private void deleteSelectedQuestion() {
        int row = adminQuestionsTable.getSelectedRow();
        if (row == -1) {
            showError("Please select a question to delete.");
            return;
        }
        
        int id = (int) adminQuestionsModel.getValueAt(row, 0);
        
        int result = JOptionPane.showConfirmDialog(frame,
            "Are you sure you want to delete this question? This action cannot be undone.",
            "Confirm Deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        
        if (result == JOptionPane.YES_OPTION) {
            try {
                deleteQuestion(id);
                refreshQuestionsTable();
                showSuccess("Question deleted successfully.");
            } catch (SQLException ex) {
                showError("Failed to delete question: " + ex.getMessage());
            }
        }
    }

    /* ------------------ Utility Methods ------------------ */

    private JPanel createHeader(String title, String subtitle) {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(CARD_BG);
        header.setBorder(new CompoundBorder(
            new MatteBorder(0, 0, 1, 0, new Color(229, 231, 235)),
            new EmptyBorder(20, 30, 20, 30)
        ));

        JPanel titlePanel = new JPanel(new BorderLayout());
        titlePanel.setBackground(CARD_BG);
        
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(FONT_H2);
        titleLabel.setForeground(TEXT_PRIMARY);
        
        JLabel subtitleLabel = new JLabel(subtitle);
        subtitleLabel.setFont(FONT_SMALL);
        subtitleLabel.setForeground(TEXT_SECONDARY);
        
        titlePanel.add(titleLabel, BorderLayout.NORTH);
        titlePanel.add(subtitleLabel, BorderLayout.CENTER);

        JPanel userPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 0));
        userPanel.setBackground(CARD_BG);
        
        if (currentUser != null) {
            JLabel userLabel = new JLabel("Welcome, " + (currentUser.fullName != null ? currentUser.fullName : currentUser.username));
            userLabel.setFont(FONT_BODY);
            userLabel.setForeground(TEXT_SECONDARY);
            userPanel.add(userLabel);
        }
        
        JButton dashboardBtn = createSecondaryButton("← Dashboard", e -> showDashboard());
        JButton logoutBtn = createDangerButton("Logout", e -> {
            currentUser = null;
            showLoginPanel();
        });
        
        userPanel.add(dashboardBtn);
        userPanel.add(logoutBtn);

        header.add(titlePanel, BorderLayout.WEST);
        header.add(userPanel, BorderLayout.EAST);

        return header;
    }

    private JTextField createStyledTextField() {
        JTextField field = new JTextField();
        field.setFont(FONT_BODY);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(209, 213, 219)),
            BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));
        field.setBackground(CARD_BG);
        return field;
    }

    private JPasswordField createStyledPasswordField() {
        JPasswordField field = new JPasswordField();
        field.setFont(FONT_BODY);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(209, 213, 219)),
            BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));
        field.setBackground(CARD_BG);
        return field;
    }

    private JButton createPrimaryButton(String text, ActionListener action) {
        JButton button = new JButton(text);
        button.setFont(FONT_BUTTON);
        button.setBackground(PRIMARY);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(12, 24, 12, 24));
        button.addActionListener(action);
        
        // Hover effects
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                button.setBackground(PRIMARY_LIGHT);
            }
            public void mouseExited(MouseEvent e) {
                button.setBackground(PRIMARY);
            }
        });
        
        return button;
    }

    private JButton createSecondaryButton(String text, ActionListener action) {
        JButton button = new JButton(text);
        button.setFont(FONT_BUTTON);
        button.setBackground(new Color(243, 244, 246));
        button.setForeground(TEXT_PRIMARY);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(209, 213, 219)),
            BorderFactory.createEmptyBorder(10, 20, 10, 20)
        ));
        button.addActionListener(action);
        
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                button.setBackground(new Color(229, 231, 235));
            }
            public void mouseExited(MouseEvent e) {
                button.setBackground(new Color(243, 244, 246));
            }
        });
        
        return button;
    }

    private JButton createSuccessButton(String text, ActionListener action) {
        JButton button = new JButton(text);
        button.setFont(FONT_BUTTON);
        button.setBackground(SUCCESS);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(12, 24, 12, 24));
        button.addActionListener(action);
        
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                button.setBackground(new Color(34, 197, 94));
            }
            public void mouseExited(MouseEvent e) {
                button.setBackground(SUCCESS);
            }
        });
        
        return button;
    }

    private JButton createDangerButton(String text, ActionListener action) {
        JButton button = new JButton(text);
        button.setFont(FONT_BUTTON);
        button.setBackground(ERROR);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
        button.addActionListener(action);
        
        button.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                button.setBackground(new Color(220, 38, 38));
            }
            public void mouseExited(MouseEvent e) {
                button.setBackground(ERROR);
            }
        });
        
        return button;
    }

    private void styleTable(JTable table) {
        table.setFont(FONT_BODY);
        table.setRowHeight(40);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.getTableHeader().setReorderingAllowed(false);
        table.setSelectionBackground(new Color(239, 246, 255));
        table.setSelectionForeground(TEXT_PRIMARY);
        
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                if (!isSelected) {
                    c.setBackground(row % 2 == 0 ? CARD_BG : new Color(249, 250, 251));
                }
                setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
                return c;
            }
        });
    }

    private void showProfile() {
        if (currentUser == null) {
            showError("Not logged in.");
            return;
        }
        
        String sql = "SELECT " +
            "COUNT(*) as total_attempts, " +
            "AVG(percentage) as avg_score, " +
            "MAX(percentage) as best_score, " +
            "SUM(time_taken) as total_time, " +
            "COUNT(DISTINCT subject_id) as subjects_tried " +
            "FROM quiz_results WHERE user_id = ?";
        
        try (ResultSet rs = dbManager.executeQuery(sql, currentUser.id)) {
            if (rs.next()) {
                int attempts = rs.getInt("total_attempts");
                double avgScore = rs.getDouble("avg_score");
                double bestScore = rs.getDouble("best_score");
                int totalTime = rs.getInt("total_time");
                int subjectsTried = rs.getInt("subjects_tried");
                
                String profileHtml = "<html><div style='max-width:500px; padding:20px;'>" +
                    "<h2 style='color:" + toHex(TEXT_PRIMARY) + "; border-bottom:2px solid " + toHex(PRIMARY) + "; padding-bottom:10px;'>User Profile</h2>" +
                    "<div style='background:" + toHex(CARD_BG) + "; border-radius:8px; padding:20px; margin:15px 0; border:1px solid #e5e7eb;'>" +
                    "<p style='margin:10px 0;'><strong>Username:</strong> " + currentUser.username + "</p>" +
                    (currentUser.fullName != null ? "<p style='margin:10px 0;'><strong>Full Name:</strong> " + currentUser.fullName + "</p>" : "") +
                    "<p style='margin:10px 0;'><strong>Account Type:</strong> " + (currentUser.isAdmin ? "Administrator" : "Standard User") + "</p>" +
                    "</div>" +
                    "<h3 style='color:" + toHex(TEXT_PRIMARY) + "; margin-top:20px;'>Performance Statistics</h3>" +
                    "<div style='background:" + toHex(CARD_BG) + "; border-radius:8px; padding:20px; margin:15px 0; border:1px solid #e5e7eb;'>" +
                    "<p style='margin:8px 0;'><strong>Total Assessments:</strong> " + attempts + "</p>" +
                    "<p style='margin:8px 0;'><strong>Average Score:</strong> " + String.format("%.1f%%", Double.isNaN(avgScore) ? 0 : avgScore) + "</p>" +
                    "<p style='margin:8px 0;'><strong>Best Score:</strong> " + String.format("%.1f%%", Double.isNaN(bestScore) ? 0 : bestScore) + "</p>" +
                    "<p style='margin:8px 0;'><strong>Subjects Attempted:</strong> " + subjectsTried + "</p>" +
                    "<p style='margin:8px 0;'><strong>Total Time Spent:</strong> " + (totalTime / 60) + " minutes</p>" +
                    "</div>" +
                    "</div></html>";
                
                JOptionPane.showMessageDialog(frame, profileHtml, "User Profile", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (SQLException ex) {
            showError("Failed to load profile: " + ex.getMessage());
        }
    }

    private void showUserHistory() {
        if (currentUser == null) return;
        
        DefaultTableModel historyModel = new DefaultTableModel(
            new String[]{"Date", "Subject", "Score", "Percentage", "Time"}, 0);
        
        String sql = "SELECT r.completed_at, s.name, r.score || '/' || r.total_questions as score, " +
                     "r.percentage, r.time_taken FROM quiz_results r " +
                     "JOIN subjects s ON r.subject_id = s.id " +
                     "WHERE r.user_id = ? ORDER BY r.completed_at DESC";
        
        try (ResultSet rs = dbManager.executeQuery(sql, currentUser.id)) {
            while (rs.next()) {
                String date = rs.getString("completed_at");
                if (date != null && date.length() >= 16) {
                    date = date.substring(0, 16).replace(" ", " at ");
                }
                historyModel.addRow(new Object[]{
                    date,
                    rs.getString("name"),
                    rs.getString("score"),
                    String.format("%.1f%%", rs.getDouble("percentage")),
                    rs.getInt("time_taken") + "s"
                });
            }
        } catch (SQLException ex) {
            showError("Failed to load history: " + ex.getMessage());
            return;
        }
        
        JTable historyTable = new JTable(historyModel);
        styleTable(historyTable);
        JScrollPane scrollPane = new JScrollPane(historyTable);
        scrollPane.setPreferredSize(new Dimension(600, 400));
        
        JOptionPane.showMessageDialog(frame, scrollPane, "Assessment History", JOptionPane.INFORMATION_MESSAGE);
    }

    private void onLogin() {
        String username = loginUserField.getText().trim();
        String password = new String(loginPassField.getPassword());
        
        if (username.isEmpty() || password.isEmpty()) {
            showError("Please enter both username and password.");
            return;
        }
        
        Optional<User> user = authenticate(username, password);
        if (user.isPresent()) {
            currentUser = user.get();
            showSuccess("Welcome back, " + (currentUser.fullName != null ? currentUser.fullName : currentUser.username) + "!");
            showDashboard();
            refreshLeaderboardTable();
        } else {
            showError("Invalid username or password. Please try again.");
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(frame, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    private void showSuccess(String message) {
        JOptionPane.showMessageDialog(frame, message, "Success", JOptionPane.INFORMATION_MESSAGE);
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#39;");
    }

    private String toHex(Color color) {
        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
    }
}