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
    private final JTextField permits = new JTextField(30);
    private final JTextField impacts = new JTextField(30);
    private final JTextArea streets = new JTextArea(3, 30);
    private final JTextField borough = new JTextField(30);
    private final JTextField watchlist = new JTextField(30);
    private final JTextArea report = new JTextArea();
    private final JTextArea messages = new JTextArea(4, 30);
    private final JButton search = new JButton("Search");
    private final JLabel status = new JLabel("Ready");
    private final List<JComponent> inputControls = new ArrayList<>();
    private boolean processing;

    public StreetWatchPanel() {
        this(new GuiSearchRunner()::search);
    }

    StreetWatchPanel(SearchOperation searchOperation) {
        super(new BorderLayout(10, 10));
        this.searchOperation = Objects.requireNonNull(searchOperation, "searchOperation");
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel heading = new JPanel();
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("StreetWatch Montréal");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        heading.add(title);
        heading.add(new JLabel("Search supplied Montréal roadwork observations from local CSV files."));
        heading.add(new JLabel("Observations do not necessarily reflect current road conditions."));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Local files and searches"));
        register(permits, "permits");
        register(impacts, "impacts");
        register(streets, "streets");
        register(borough, "borough");
        register(watchlist, "watchlist");
        register(search, "search");
        addRow(form, 0, "Permits CSV", permits, browseButton(permits, "permitsBrowse", "csv"));
        addRow(form, 1, "Street impacts CSV", impacts, browseButton(impacts, "impactsBrowse", "csv"));
        addRow(form, 2, "Street searches", new JScrollPane(streets), new JLabel("One per line (OR)"));
        addRow(form, 3, "Borough (optional)", borough, new JLabel("Blank = all boroughs"));
        JButton clearWatchlist = new JButton("Remove");
        register(clearWatchlist, "watchlistRemove");
        clearWatchlist.addActionListener(event -> watchlist.setText(""));
        JPanel watchlistButtons = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        watchlistButtons.add(browseButton(watchlist, "watchlistBrowse", "txt"));
        watchlistButtons.add(clearWatchlist);
        addRow(form, 4, "Watchlist (optional)", watchlist, watchlistButtons);
        JLabel guidance = new JLabel("Blank street lines are ignored. Street and watchlist searches combine using OR.");
        GridBagConstraints hint = new GridBagConstraints();
        hint.gridy = 5;
        hint.gridwidth = 3;
        hint.anchor = GridBagConstraints.WEST;
        hint.insets = new Insets(6, 6, 6, 6);
        form.add(guidance, hint);
        streets.setToolTipText("Each nonblank line is a literal search, including any # characters or quotes.");
        streets.getAccessibleContext().setAccessibleName("Street searches, one per line");
        borough.setToolTipText("Optional exact borough name, using existing case and accent normalization.");

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.add(heading, BorderLayout.NORTH);
        top.add(form, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        configureOutput(report, "report", "Search report");
        configureOutput(messages, "messages", "Validation warnings and errors");
        JSplitPane output = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                outputPane("Results", report), outputPane("Messages", messages));
        output.setResizeWeight(0.75);
        add(output, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(10, 0));
        status.setName("status");
        footer.add(status, BorderLayout.CENTER);
        footer.add(search, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
        search.addActionListener(event -> startSearch());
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
        report.setText("");
        messages.setText("");

        // Read Swing fields here, on the EDT. The worker only receives ordinary Java values.
        final Path permitsPath;
        final Path impactsPath;
        final Optional<Path> watchlistPath;
        List<String> terms = streets.getText().lines().filter(line -> !line.isBlank()).toList();
        Optional<String> boroughFilter = borough.getText().isBlank()
                ? Optional.empty() : Optional.of(borough.getText());
        try {
            if (permits.getText().isBlank() || impacts.getText().isBlank()) {
                throw new IllegalArgumentException("Select both the permits CSV and the street impacts CSV.");
            }
            if (terms.isEmpty() && watchlist.getText().isBlank()) {
                throw new IllegalArgumentException("Enter at least one street search or select a watchlist.");
            }
            permitsPath = Path.of(permits.getText());
            impactsPath = Path.of(impacts.getText());
            watchlistPath = watchlist.getText().isBlank() ? Optional.empty() : Optional.of(Path.of(watchlist.getText()));
        } catch (IllegalArgumentException ex) {
            showFailure(ex.getMessage());
            return;
        }

        setProcessing(true);
        status.setText("Processing");
        new SwingWorker<GuiSearchRunner.Result, Void>() {
            @Override
            protected GuiSearchRunner.Result doInBackground() {
                return searchOperation.search(permitsPath, impactsPath, terms, boroughFilter, watchlistPath);
            }

            @Override
            protected void done() {
                try {
                    GuiSearchRunner.Result result = get();
                    report.setText(result.report());
                    messages.setText(result.diagnostics());
                    if (result.exitCode() != 0) {
                        status.setText("Failed");
                    } else if (!result.diagnostics().isBlank()) {
                        status.setText("Completed with warnings");
                    } else {
                        status.setText("Completed");
                        messages.setText("No validation warnings or errors.");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showFailure("Search interrupted. Please try again.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    showFailure("Unexpected search failure (" + cause.getClass().getSimpleName() + "): "
                            + Objects.toString(cause.getMessage(), "No further details available."));
                } finally {
                    report.setCaretPosition(0);
                    messages.setCaretPosition(0);
                    setProcessing(false);
                }
            }
        }.execute();
    }

    private void showFailure(String message) {
        report.setText("");
        messages.setText(message);
        messages.setCaretPosition(0);
        status.setText("Failed");
    }

    private void setProcessing(boolean busy) {
        processing = busy;
        inputControls.forEach(control -> control.setEnabled(!busy));
    }
}
