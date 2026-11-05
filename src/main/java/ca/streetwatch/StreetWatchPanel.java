package ca.streetwatch;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

/** Swing components are created and accessed on the Event Dispatch Thread. */
public final class StreetWatchPanel extends JPanel {
    // A small test seam allows slow/failing searches without replacing the real adapter.
    @FunctionalInterface
    interface SearchOperation {
        GuiSearchRunner.Result search(Path permits, Path impacts, List<String> streets,
                                      Optional<String> borough, Optional<Path> watchlist);
    }

    private final SearchOperation searchOperation;
    private final JTextField permitsPathField = new JTextField(30);
    private final JTextField impactsPathField = new JTextField(30);
    private final JTextArea streetSearchArea = new JTextArea(3, 30);
    private final JTextField boroughField = new JTextField(30);
    private final JTextField watchlistPathField = new JTextField(30);
    private final JTextArea reportArea = new JTextArea();
    private final JTextArea messagesArea = new JTextArea(4, 30);
    private final JButton searchButton = new JButton("Search");
    private final JLabel statusLabel = new JLabel("Ready");
    private final List<JComponent> inputControls = new ArrayList<>();
    private boolean processing;

    public StreetWatchPanel() {
        this(new GuiSearchRunner()::search);
    }

    StreetWatchPanel(SearchOperation searchOperation) {
        super(new BorderLayout(10, 10));
        this.searchOperation = Objects.requireNonNull(searchOperation, "searchOperation");
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.add(createHeading(), BorderLayout.NORTH);
        top.add(createSearchForm(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        configureOutput(reportArea, "report", "Search report");
        configureOutput(messagesArea, "messages", "Validation warnings and errors");
        JSplitPane output = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                outputPane("Results", reportArea), outputPane("Messages", messagesArea));
        output.setResizeWeight(0.75);
        add(output, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(10, 0));
        statusLabel.setName("status");
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(searchButton, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
        searchButton.addActionListener(event -> startSearch());
    }

    private JPanel createHeading() {
        JPanel heading = new JPanel();
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("StreetWatch Montréal");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        heading.add(title);
        heading.add(new JLabel("Search supplied Montréal roadwork observations from local CSV files."));
        heading.add(new JLabel("Observations do not necessarily reflect current road conditions."));
        return heading;
    }

    private JPanel createSearchForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Local files and searches"));
        register(permitsPathField, "permits");
        register(impactsPathField, "impacts");
        register(streetSearchArea, "streets");
        register(boroughField, "borough");
        register(watchlistPathField, "watchlist");
        register(searchButton, "search");
        addRow(form, 0, "Permits CSV", permitsPathField, browseButton(permitsPathField, "permitsBrowse", "csv"));
        addRow(form, 1, "Street impacts CSV", impactsPathField, browseButton(impactsPathField, "impactsBrowse", "csv"));
        addRow(form, 2, "Street searches", new JScrollPane(streetSearchArea), new JLabel("One per line (OR)"));
        addRow(form, 3, "Borough (optional)", boroughField, new JLabel("Blank = all boroughs"));
        JButton clearWatchlist = new JButton("Remove");
        register(clearWatchlist, "watchlistRemove");
        clearWatchlist.addActionListener(event -> watchlistPathField.setText(""));
        JPanel watchlistButtons = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        watchlistButtons.add(browseButton(watchlistPathField, "watchlistBrowse", "txt"));
        watchlistButtons.add(clearWatchlist);
        addRow(form, 4, "Watchlist (optional)", watchlistPathField, watchlistButtons);
        JLabel guidance = new JLabel("Blank street lines are ignored. Street and watchlist searches combine using OR.");
        GridBagConstraints hint = new GridBagConstraints();
        hint.gridy = 5;
        hint.gridwidth = 3;
        hint.anchor = GridBagConstraints.WEST;
        hint.insets = new Insets(6, 6, 6, 6);
        form.add(guidance, hint);
        streetSearchArea.setToolTipText("Each nonblank line is a literal search, including any # characters or quotes.");
        streetSearchArea.getAccessibleContext().setAccessibleName("Street searches, one per line");
        boroughField.setToolTipText("Optional exact borough name, using existing case and accent normalization.");
        return form;
    }

    private void register(JComponent component, String name) {
        component.setName(name);
        inputControls.add(component);
    }

    private JButton browseButton(JTextField destination, String name, String extension) {
        JButton button = new JButton("Browse…");
        register(button, name);
        button.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(extension.equals("csv") ? "Select a local CSV file" : "Select a local watchlist");
            chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
            chooser.setFileFilter(new FileNameExtensionFilter(extension.toUpperCase() + " files", extension));
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                destination.setText(chooser.getSelectedFile().getAbsolutePath());
                destination.setCaretPosition(0);
            }
        });
        return button;
    }

    private static void addRow(JPanel form, int row, String labelText, JComponent field, JComponent action) {
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridy = row;
        cell.insets = new Insets(4, 6, 4, 6);
        cell.anchor = GridBagConstraints.WEST;
        JLabel label = new JLabel(labelText);
        label.setLabelFor(field);
        cell.gridx = 0;
        form.add(label, cell);
        cell.gridx = 1;
        cell.weightx = 1;
        cell.fill = GridBagConstraints.HORIZONTAL;
        form.add(field, cell);
        cell.gridx = 2;
        cell.weightx = 0;
        cell.fill = GridBagConstraints.NONE;
        form.add(action, cell);
    }

    private static void configureOutput(JTextArea area, String name, String accessibleName) {
        area.setName(name);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(8, 8, 8, 8));
        area.getAccessibleContext().setAccessibleName(accessibleName);
    }

    private static JScrollPane outputPane(String title, JTextArea area) {
        JScrollPane pane = new JScrollPane(area);
        pane.setBorder(BorderFactory.createTitledBorder(title));
        return pane;
    }

    private void startSearch() {
        if (processing) return;
        reportArea.setText("");
        messagesArea.setText("");

        // Read Swing fields here, on the EDT. The worker only receives ordinary Java values.
        final Path permitsPath;
        final Path impactsPath;
        final Optional<Path> watchlistPath;
        List<String> terms = streetSearchArea.getText().lines().filter(line -> !line.isBlank()).toList();
        Optional<String> boroughFilter = boroughField.getText().isBlank()
                ? Optional.empty() : Optional.of(boroughField.getText());
        if (!validateRequiredInputs(terms)) {
            return;
        }
        try {
            permitsPath = Path.of(permitsPathField.getText());
            impactsPath = Path.of(impactsPathField.getText());
            watchlistPath = watchlistPathField.getText().isBlank()
                    ? Optional.empty() : Optional.of(Path.of(watchlistPathField.getText()));
        } catch (IllegalArgumentException ex) {
            showFailure(ex.getMessage());
            return;
        }

        runSearchInBackground(permitsPath, impactsPath, terms, boroughFilter, watchlistPath);
    }

    private boolean validateRequiredInputs(List<String> terms) {
        if (permitsPathField.getText().isBlank() || impactsPathField.getText().isBlank()) {
            showFailure("Select both the permits CSV and the street impacts CSV.");
            return false;
        }
        if (terms.isEmpty() && watchlistPathField.getText().isBlank()) {
            showFailure("Enter at least one street search or select a watchlist.");
            return false;
        }
        return true;
    }

    private void runSearchInBackground(Path permitsPath, Path impactsPath, List<String> terms,
                                       Optional<String> boroughFilter, Optional<Path> watchlistPath) {
        setProcessing(true);
        statusLabel.setText("Processing");
        new SwingWorker<GuiSearchRunner.Result, Void>() {
            @Override
            protected GuiSearchRunner.Result doInBackground() {
                return searchOperation.search(permitsPath, impactsPath, terms, boroughFilter, watchlistPath);
            }

            // Swing calls done() on the EDT, where it is safe to update components.
            @Override
            protected void done() {
                try {
                    GuiSearchRunner.Result result = get();
                    displayResult(result);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showFailure("Search interrupted. Please try again.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    showFailure("Unexpected search failure (" + cause.getClass().getSimpleName() + "): "
                            + Objects.toString(cause.getMessage(), "No further details available."));
                } finally {
                    reportArea.setCaretPosition(0);
                    messagesArea.setCaretPosition(0);
                    setProcessing(false);
                }
            }
        }.execute();
    }

    private void displayResult(GuiSearchRunner.Result result) {
        reportArea.setText(result.report());
        messagesArea.setText(result.diagnostics());
        if (result.exitCode() != 0) {
            statusLabel.setText("Failed");
        } else if (!result.diagnostics().isBlank()) {
            statusLabel.setText("Completed with warnings");
        } else {
            statusLabel.setText("Completed");
            messagesArea.setText("No validation warnings or errors.");
        }
    }

    private void showFailure(String message) {
        reportArea.setText("");
        messagesArea.setText(message);
        messagesArea.setCaretPosition(0);
        statusLabel.setText("Failed");
    }

    private void setProcessing(boolean busy) {
        processing = busy;
        for (JComponent control : inputControls) {
            control.setEnabled(!busy);
        }
    }
}
