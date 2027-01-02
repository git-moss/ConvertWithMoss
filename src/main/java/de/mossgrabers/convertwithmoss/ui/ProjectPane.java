// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.ui;

import java.io.File;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.project.core.IProjectDestination;
import de.mossgrabers.convertwithmoss.project.core.IProjectSource;
import de.mossgrabers.convertwithmoss.project.core.InfoSettingsUI;
import de.mossgrabers.convertwithmoss.project.core.ProjectBackend;
import de.mossgrabers.convertwithmoss.project.core.ProjectSettings;
import de.mossgrabers.convertwithmoss.project.core.ProjectSettings.ExistingProjects;
import de.mossgrabers.tools.ui.BasicConfig;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.TraversalManager;
import de.mossgrabers.tools.ui.control.TitledSeparator;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import javafx.collections.FXCollections;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;


/**
 * The source and the destination area of the project mode. It has its own widgets and settings, so
 * nothing is lost if the user switches between multi-samples and projects.
 *
 * @author Jürgen Moßgraber
 */
class ProjectPane
{
    private static final String     SOURCE_BATCH_MODE      = ProjectBackend.CONFIG_PREFIX + "SourceBatchMode";
    private static final String     SOURCE_FORMAT          = ProjectBackend.CONFIG_PREFIX + "SourceFormat";
    private static final String     DESTINATION_FORMAT     = ProjectBackend.CONFIG_PREFIX + "DestinationFormat";

    private final Stage             stage;
    private final BasicConfig       config;
    private final ProjectBackend    backend;
    private final INotifier         notifier;

    private final HBox              pane                   = new HBox ();
    private final ComboBox<String>  sourcePathField        = new ComboBox<> ();
    private final ComboBox<String>  destinationPathField   = new ComboBox<> ();
    private final ChoiceBox<String> sourceModeChoiceBox;
    private final Button            sourceSelectButton;
    private final Button            destinationSelectButton;
    private final TaskPane          sourceTaskPane;
    private final TaskPane          destinationTaskPane;

    private final PathHistory       sourcePathHistory      = new PathHistory (ProjectBackend.CONFIG_PREFIX + "SourcePath");
    private final PathHistory       sourceFileHistory      = new PathHistory (ProjectBackend.CONFIG_PREFIX + "SourceFile");
    private final PathHistory       destinationPathHistory = new PathHistory (ProjectBackend.CONFIG_PREFIX + "DestinationPath");


    /**
     * Constructor.
     *
     * @param stage The window, which is the owner of the selection dialogs
     * @param config The configuration
     * @param backend The sources and destinations
     * @param notifier Where to report wrong settings
     */
    public ProjectPane (final Stage stage, final BasicConfig config, final ProjectBackend backend, final INotifier notifier)
    {
        this.stage = stage;
        this.config = config;
        this.backend = backend;
        this.notifier = notifier;

        // -----------------------------------------------------------
        // Source pane

        this.sourceModeChoiceBox = new ChoiceBox<> (FXCollections.observableArrayList (Functions.getText ("@IDS_MAIN_SOURCE_FOLDER"), Functions.getText ("@IDS_MAIN_SOURCE_FILE")));
        this.sourceModeChoiceBox.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SOURCE_BATCH_TOOLTIP")));

        this.sourceSelectButton = new Button (Functions.getText ("@IDS_MAIN_SELECT_SOURCE"));
        this.sourceSelectButton.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SELECT_SOURCE_PROJECT_TOOLTIP")));
        this.sourceSelectButton.setOnAction (_ -> this.selectSource ());

        this.sourcePathField.setMaxWidth (Double.MAX_VALUE);
        this.sourcePathField.getSelectionModel ().selectedItemProperty ().addListener ((_, _, path) -> this.selectFormatFor (path));

        this.sourceTaskPane = new TaskPane (backend.getSources (), _ -> true);
        final BorderPane sourcePane = createPane ("@IDS_MAIN_SOURCE_HEADER", this.sourceModeChoiceBox, this.sourcePathField, this.sourceSelectButton, this.sourceTaskPane);

        // -----------------------------------------------------------
        // Destination pane

        this.destinationSelectButton = new Button (Functions.getText ("@IDS_MAIN_SELECT_DESTINATION"));
        this.destinationSelectButton.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SELECT_DESTINATION_TOOLTIP")));
        this.destinationSelectButton.setOnAction (_ -> this.selectDestinationFolder ());

        this.destinationPathField.setMaxWidth (Double.MAX_VALUE);

        this.destinationTaskPane = new TaskPane (backend.getDestinations (), _ -> true);
        final BorderPane destinationPane = createPane ("@IDS_MAIN_DESTINATION_HEADER", null, this.destinationPathField, this.destinationSelectButton, this.destinationTaskPane);

        this.pane.setFillHeight (true);
        this.pane.getChildren ().addAll (sourcePane, destinationPane);
    }


    private static BorderPane createPane (final String title, final Node leftNode, final ComboBox<String> pathField, final Button selectButton, final TaskPane taskPane)
    {
        final BoxPanel upperPart = new BoxPanel (Orientation.VERTICAL);
        final TitledSeparator header = new TitledSeparator (Functions.getText (title));
        header.setLabelFor (pathField);
        upperPart.addComponent (header);
        upperPart.addComponent (new BorderPane (pathField, null, selectButton, null, leftNode));

        final BorderPane borderPane = new BorderPane ();
        borderPane.setTop (upperPart.getPane ());
        borderPane.setCenter (taskPane.getPane ());
        HBox.setHgrow (borderPane, Priority.ALWAYS);
        // Both areas always have the same width
        borderPane.setPrefWidth (TaskPane.PANE_WIDTH);
        return borderPane;
    }


    /**
     * Get the pane which contains the source and the destination area.
     *
     * @return The pane
     */
    public Pane getPane ()
    {
        return this.pane;
    }


    /**
     * Move the focus to the search field of the source formats.
     */
    public void requestSearchFocus ()
    {
        this.sourceTaskPane.requestSearchFocus ();
    }


    /**
     * Add all widgets to the TAB order.
     *
     * @param traversalManager The traversal manager to add them to
     */
    public void addTo (final TraversalManager traversalManager)
    {
        traversalManager.add (this.sourceModeChoiceBox);
        traversalManager.add (this.sourcePathField);
        traversalManager.add (this.sourceSelectButton);
        this.sourceTaskPane.addTo (traversalManager);

        traversalManager.add (this.destinationPathField);
        traversalManager.add (this.destinationSelectButton);
        this.destinationTaskPane.addTo (traversalManager);
    }


    /**
     * Load all settings of the project mode.
     */
    public void loadConfiguration ()
    {
        for (final IProjectSource<?> source: this.backend.getSources ())
            source.getSettings ().loadSettings (this.config);
        for (final IProjectDestination<?> destination: this.backend.getDestinations ())
            destination.getSettings ().loadSettings (this.config);

        selectFormat (this.sourceTaskPane, this.config.getProperty (SOURCE_FORMAT));
        selectFormat (this.destinationTaskPane, this.config.getProperty (DESTINATION_FORMAT));

        this.sourcePathHistory.load (this.config);
        this.sourceFileHistory.load (this.config);
        this.destinationPathHistory.load (this.config);

        this.sourceModeChoiceBox.getSelectionModel ().select (this.config.getBoolean (SOURCE_BATCH_MODE, false) ? 0 : 1);
        this.showSourceMode ();
        // Set after the initial selection, since there is no path to store yet
        this.sourceModeChoiceBox.setOnAction (_ -> this.toggleBatchMode ());

        configurePathField (this.sourcePathField, () -> !this.isBatchMode ());
        configurePathField (this.destinationPathField, () -> false);
        showHistory (this.destinationPathHistory, this.destinationPathField);
    }


    /**
     * Save all settings of the project mode.
     */
    public void saveConfiguration ()
    {
        this.updateSourceHistory (this.getActiveSourceHistory ());
        this.sourcePathHistory.save (this.config);
        this.sourceFileHistory.save (this.config);
        this.config.setBoolean (SOURCE_BATCH_MODE, this.isBatchMode ());
        this.updateDestinationHistory (this.destinationPathField.getEditor ().getText ());
        this.destinationPathHistory.save (this.config);

        for (final IProjectSource<?> source: this.backend.getSources ())
            source.getSettings ().saveSettings (this.config);
        for (final IProjectDestination<?> destination: this.backend.getDestinations ())
            destination.getSettings ().saveSettings (this.config);

        saveFormat (this.sourceTaskPane, SOURCE_FORMAT, this.config);
        saveFormat (this.destinationTaskPane, DESTINATION_FORMAT, this.config);
    }


    /**
     * Check all settings.
     *
     * @param createFolderStructure True to create the sub-folders of the source in the output
     *            folder
     * @param addNewFiles True to only add projects which are not already present
     * @param onlyAnalyse True to only read the projects but not to write them
     * @return The settings for the conversion or empty if there is something wrong, about which the
     *         user was informed
     */
    public Optional<ProjectSettings> createSettings (final boolean createFolderStructure, final boolean addNewFiles, final boolean onlyAnalyse)
    {
        final File sourcePath = new File (this.getSourcePath ()).getAbsoluteFile ();
        final boolean isFile = sourcePath.isFile ();
        if (this.getSourcePath ().isBlank () || !isFile && !sourcePath.isDirectory ())
        {
            Functions.message ("@IDS_NOTIFY_SOURCE_DOES_NOT_EXIST", this.getSourcePath ());
            this.sourcePathField.requestFocus ();
            return Optional.empty ();
        }
        this.updateSourceHistory (this.getActiveSourceHistory ());

        final File outputFolder = new File (this.destinationPathField.getEditor ().getText ());
        if (!outputFolder.exists () && !outputFolder.mkdirs ())
        {
            Functions.message ("@IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED", outputFolder.getAbsolutePath ());
            this.destinationPathField.requestFocus ();
            return Optional.empty ();
        }
        if (!outputFolder.isDirectory ())
        {
            Functions.message ("@IDS_NOTIFY_FOLDER_DESTINATION_NOT_A_FOLDER", outputFolder.getAbsolutePath ());
            this.destinationPathField.requestFocus ();
            return Optional.empty ();
        }
        this.updateDestinationHistory (outputFolder.getAbsolutePath ());

        final int selectedSource = this.sourceTaskPane.getSelectedFormatIndex ();
        if (selectedSource < 0)
        {
            Functions.message ("@IDS_NOTIFY_SELECT_SOURCE_FORMAT");
            return Optional.empty ();
        }
        final int selectedDestination = this.destinationTaskPane.getSelectedFormatIndex ();
        if (selectedDestination < 0)
        {
            Functions.message ("@IDS_NOTIFY_SELECT_DESTINATION_FORMAT");
            return Optional.empty ();
        }

        final IProjectSource<?> source = this.backend.getSources ().get (selectedSource);
        final IProjectDestination<?> destination = this.backend.getDestinations ().get (selectedDestination);
        if (!source.getSettings ().checkSettingsUI (this.notifier) || !destination.getSettings ().checkSettingsUI (this.notifier))
            return Optional.empty ();

        // Always ask for a single file, otherwise nothing would happen if the project already
        // exists
        final ExistingProjects existingProjects = addNewFiles && !isFile ? ExistingProjects.SKIP : ExistingProjects.ASK;
        final File sourceFolder = isFile ? sourcePath.getParentFile () : sourcePath;
        final List<File> sourceFiles = isFile ? List.of (sourcePath) : List.of ();
        return Optional.of (new ProjectSettings (source, destination, sourceFolder, sourceFiles, outputFolder, createFolderStructure, existingProjects, onlyAnalyse));
    }


    private boolean isBatchMode ()
    {
        return this.sourceModeChoiceBox.getSelectionModel ().getSelectedIndex () == 0;
    }


    private PathHistory getActiveSourceHistory ()
    {
        return this.isBatchMode () ? this.sourcePathHistory : this.sourceFileHistory;
    }


    /**
     * Switch between converting all projects of a folder and one single file. Both have a path
     * history of their own, which is exchanged here.
     */
    private void toggleBatchMode ()
    {
        // The entered path belongs to the mode which is being left
        this.updateSourceHistory (this.isBatchMode () ? this.sourceFileHistory : this.sourcePathHistory);
        this.showSourceMode ();
    }


    private void showSourceMode ()
    {
        showHistory (this.getActiveSourceHistory (), this.sourcePathField);
        for (final IProjectSource<?> source: this.backend.getSources ())
            if (source.getSettings () instanceof final InfoSettingsUI infoSettings)
                infoSettings.setBatchMode (this.isBatchMode ());
    }


    private void selectSource ()
    {
        final File currentPath = new File (this.getSourcePath ()).getAbsoluteFile ();
        final File currentFolder = currentPath.isDirectory () ? currentPath : currentPath.getParentFile ();
        if (!this.getSourcePath ().isBlank () && currentFolder != null && currentFolder.isDirectory ())
            this.config.setActivePath (currentFolder);

        final Optional<File> file = this.isBatchMode () ? Functions.getFolderFromUser (this.stage, this.config, "@IDS_MAIN_SELECT_SOURCE_HEADER") : SourceFileSelector.selectFile (this.stage, this.config, this.sourceTaskPane);
        if (file.isPresent ())
            this.sourcePathField.getEditor ().setText (file.get ().getAbsolutePath ());
    }


    private void selectDestinationFolder ()
    {
        final File currentDestinationPath = new File (this.destinationPathField.getEditor ().getText ());
        if (currentDestinationPath.isDirectory ())
            this.config.setActivePath (currentDestinationPath);
        final Optional<File> file = Functions.getFolderFromUser (this.stage, this.config, "@IDS_MAIN_SELECT_DESTINATION_HEADER");
        if (file.isPresent ())
            this.destinationPathField.getEditor ().setText (file.get ().getAbsolutePath ());
    }


    /**
     * Select the source format which matches the given file or folder. This is the one with which
     * it was converted before or the one which has the same file ending.
     *
     * @param path The path of the file or folder
     */
    private void selectFormatFor (final String path)
    {
        if (path == null)
            return;

        final Optional<String> type = this.getActiveSourceHistory ().getType (path);
        if (type.isPresent ())
        {
            this.sourceTaskPane.selectFormat (type.get ());
            return;
        }

        final int format = SourceFileSelector.findSourceFormat (this.backend.getSources (), new File (path));
        if (format >= 0)
            this.sourceTaskPane.setSelectedFormat (format);
    }


    private String getSourcePath ()
    {
        return this.sourcePathField.getEditor ().getText ();
    }


    private void updateSourceHistory (final PathHistory history)
    {
        final String path = this.getSourcePath ();
        if (!path.isBlank ())
            history.update (path, this.sourceTaskPane.getSelectedFormatName ());
    }


    private void updateDestinationHistory (final String path)
    {
        if (!path.isBlank ())
            this.destinationPathHistory.update (path, "");
    }


    private static void configurePathField (final ComboBox<String> pathField, final BooleanSupplier showFiles)
    {
        pathField.setEditable (true);
        SystemShortcuts.keepWorkingIn (pathField);
        PathCompletion.install (pathField, showFiles);
    }


    private static void showHistory (final PathHistory history, final ComboBox<String> pathField)
    {
        final List<String> paths = history.getPaths ();
        pathField.getItems ().setAll (paths);
        pathField.getEditor ().setText (paths.isEmpty () ? "" : paths.get (0));
    }


    /**
     * Select a format by its prefix. The position in the list is not stored since it changes if
     * another format is added.
     *
     * @param taskPane The pane which contains the formats
     * @param prefix The prefix, the first format is selected if it is null or unknown
     */
    private static void selectFormat (final TaskPane taskPane, final String prefix)
    {
        int format = 0;
        final List<? extends ICoreTask<?>> tasks = taskPane.getTasks ();
        for (int i = 0; i < tasks.size (); i++)
            if (tasks.get (i).getPrefix ().equals (prefix))
                format = i;
        taskPane.setSelectedFormat (format);
    }


    private static void saveFormat (final TaskPane taskPane, final String key, final BasicConfig config)
    {
        final int format = taskPane.getSelectedFormatIndex ();
        if (format >= 0)
            config.setProperty (key, taskPane.getTasks ().get (format).getPrefix ());
    }
}
