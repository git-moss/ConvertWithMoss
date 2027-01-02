// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.ui;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import de.mossgrabers.convertwithmoss.core.ContentsEntry;
import de.mossgrabers.convertwithmoss.core.ConverterBackend;
import de.mossgrabers.convertwithmoss.core.DetectSettings;
import de.mossgrabers.convertwithmoss.core.IMultisampleSource;
import de.mossgrabers.convertwithmoss.core.INotifier;
import de.mossgrabers.convertwithmoss.core.creator.ICreator;
import de.mossgrabers.convertwithmoss.core.detector.IDetector;
import de.mossgrabers.convertwithmoss.project.core.ProjectBackend;
import de.mossgrabers.convertwithmoss.project.core.ProjectSettings;
import de.mossgrabers.tools.OperatingSystem;
import de.mossgrabers.tools.ui.AbstractFrame;
import de.mossgrabers.tools.ui.EndApplicationException;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.TraversalManager;
import de.mossgrabers.tools.ui.control.TitledSeparator;
import de.mossgrabers.tools.ui.control.loggerbox.LoggerBox;
import de.mossgrabers.tools.ui.control.loggerbox.LoggerBoxLogger;
import de.mossgrabers.tools.ui.panel.BasePanel;
import de.mossgrabers.tools.ui.panel.BoxPanel;
import de.mossgrabers.tools.ui.panel.ButtonPanel;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.BlendMode;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;


/**
 * The sample converter application.
 *
 * @author Jürgen Moßgraber
 */
public class MainFrame extends AbstractFrame implements INotifier
{
    private static final int       MAXIMUM_NUMBER_OF_LOG_ENTRIES       = 100000;
    /** The minimum width of all buttons in the column on the right. */
    private static final double    BUTTON_WIDTH                        = 150;
    /** The minimum height of these buttons, leaves some space around the icons. */
    private static final double    BUTTON_HEIGHT                       = 42;

    private static final String    MODE                                = "Mode";
    private static final String    MODE_MULTI_SAMPLE                   = "multisample";
    private static final String    MODE_PROJECT                        = "project";
    private static final String    ENABLE_DARK_MODE                    = "EnableDarkMode";
    private static final String    ANALYSIS_DETAILS                    = "AnalysisDetails";
    private static final String    CHECK_SAMPLE_PITCH                  = "CheckSamplePitch";
    private static final String    CHECK_LOOP_CLICKS                   = "CheckLoopClicks";
    private static final String    DESTINATION_CREATE_FOLDER_STRUCTURE = "DestinationCreateFolderStructure";
    private static final String    DESTINATION_CREATE_CATEGORY_FOLDERS = "DestinationCreateCategoryFolders";
    private static final String    DESTINATION_ADD_NEW_FILES           = "DestinationAddNewFiles";
    private static final String    DESTINATION_FORMAT                  = "DestinationFormat";
    private static final String    DESTINATION_TYPE                    = "DestinationType";
    private static final String    SOURCE_BATCH_MODE                   = "SourceBatchMode";
    private static final String    PRESET_LIBRARY_FILENAME             = "PresetLibraryFilename";
    private static final String    PERFORMANCE_LIBRARY_FILENAME        = "PerformanceLibraryFilename";
    private static final String    PROCESSING_ENABLE                   = "ProcessingEnable";
    private static final String    PROCESSING_ENABLE_NORMALIZE         = "ProcessingEnableNormalize";
    private static final String    PROCESSING_MAKE_MONO                = "ProcessingMakeMono";
    private static final String    PROCESSING_ENABLE_TRIM_SAMPLE       = "ProcessingEnableTrimSample";
    private static final String    PROCESSING_MAX_NUMBER_OF_SAMPLES    = "ProcessingMaxNumberOfSamples";
    private static final String    PROCESSING_REDUCE_BIT_DEPTH         = "ProcessingReduceBitDepth";
    private static final String    PROCESSING_REDUCE_FREQUENCY         = "ProcessingReduceFrequency";
    private static final String    PROCESSING_ALWAYS_RESAMPLE          = "ProcessingAlwaysResample";
    private static final String    PROCESSING_LOOP_CROSSFADES          = "ProcessingLoopCrossfades";
    private static final String    PROCESSING_SNAP_LOOPS               = "ProcessingSnapLoops";
    private static final String    PROCESSING_UNROLL_LOOPS             = "ProcessingUnrollLoops";
    private static final String    PROCESSING_CROSSFADE_CLICKING       = "ProcessingCrossfadeClicking";
    private static final String    PROCESSING_TRANSPOSE                = "ProcessingTranspose";
    private static final String    PROCESSING_TRANSPOSE_TO_PITCH       = "ProcessingTransposeToPitch";

    private static final int       DEST_TYPE_PRESET                    = 0;
    private static final int       DEST_TYPE_PRESET_LIBRARY            = 1;
    private static final int       DEST_TYPE_PERFORMANCE               = 2;
    private static final int       DEST_TYPE_PERFORMANCE_LIBRARY       = 3;

    private BorderPane             mainPane;
    private BorderPane             executePane;
    private HBox                   multiSamplesPane;
    private ProjectPane            projectPane;
    private ModeSwitch             modeSwitch;
    private final ComboBox<String> sourcePathField                     = new ComboBox<> ();
    private final ComboBox<String> destinationPathField                = new ComboBox<> ();

    private Button                 convertButton;
    private Button                 analyseButton;
    private Button                 closeButton;
    private Button                 cancelButton;
    private Button                 processingButton;
    private Button                 settingsButton;
    private Button                 sourceFolderSelectButton;
    private ChoiceBox<String>      sourceModeChoiceBox;
    private Button                 contentsButton;
    private Button                 clearSelectionButton;
    private Label                  selectionLabel;
    private HBox                   selectionPane;
    private Button                 destinationFolderSelectButton;

    private final TabPane          destinationTypeTabPane              = new TabPane ();

    private final PathHistory      sourcePathHistory                   = new PathHistory ("SourcePath");
    private final PathHistory      sourceFileHistory                   = new PathHistory ("SourceFile");
    private final PathHistory      destinationPathHistory              = new PathHistory ("DestinationPath");

    private final LoggerBoxLogger  logger                              = new LoggerBoxLogger (MAXIMUM_NUMBER_OF_LOG_ENTRIES);
    private final LoggerBox        loggingArea                         = new LoggerBox (this.logger);
    private final TraversalManager traversalManager                    = new TraversalManager ();

    private FileWriter             logWriter;
    private boolean                combineWithPreviousMessage          = false;
    private TextField              presetLibraryFilename;
    private TextField              performanceLibraryFilename;
    private final ConverterBackend backend;
    private final ProjectBackend   projectBackend;
    private final ExecutorService  projectExecutor                     = Executors.newSingleThreadExecutor ();

    private SettingsDialog         settingsDialog;
    private ProcessingDialog       processingDialog;
    private ContentsDialog         contentsDialog;
    private boolean                isContentsRun                       = false;
    private int                    numberOfFoundSources                = 0;
    private int                    numberOfSelectedSources             = 0;
    private final DetectSettings   detectSettings                      = new DetectSettings ();

    // The format of the last contents run, which is the one to read from when listening to a preset
    private IDetector<?>           contentsDetector;
    private boolean                contentsDetectPerformances          = false;
    // Keeps the last source which was listened to, so that playing it again is instant. Only one is
    // kept, since the samples of a preset of a disk image can be quite large
    private ContentsEntry          auditionEntry;
    private IMultisampleSource     auditionSource;
    private volatile boolean       isLoggingSuppressed                 = false;

    // Parameters of Settings dialog
    private boolean                addNewFiles;
    private boolean                enableDarkMode;
    private TaskPane               sourceTaskPane;
    private TaskPane               destinationTaskPane;


    /**
     * Constructor.
     *
     * @throws EndApplicationException Startup crash
     */
    public MainFrame () throws EndApplicationException
    {
        super ("de/mossgrabers/convertwithmoss", 1280, 840);

        this.backend = new ConverterBackend (this);
        this.projectBackend = new ProjectBackend (this);
    }


    /** {@inheritDoc} */
    @Override
    public void initialise (final Stage stage, final Optional<String> baseTitleOptional) throws EndApplicationException
    {
        super.initialise (stage, baseTitleOptional, true, true, true);

        final Stage theStage = this.getStage ();
        this.settingsDialog = new SettingsDialog (theStage);
        this.processingDialog = new ProcessingDialog (theStage);
        this.contentsDialog = new ContentsDialog (theStage, this.config);

        // -----------------------------------------------------------
        // The main button panel

        final ButtonPanel upperButtonPanel = new ButtonPanel (Orientation.VERTICAL);
        this.convertButton = setupButton (upperButtonPanel, "Convert", "@IDS_MAIN_CONVERT", "@IDS_MAIN_CONVERT_TOOLTIP");
        this.convertButton.setDefaultButton (true);
        this.convertButton.setOnAction (_ -> this.execute (false));
        this.analyseButton = setupButton (upperButtonPanel, "Analyse", "@IDS_MAIN_ANALYSE", "@IDS_MAIN_ANALYSE_TOOLTIP");
        this.analyseButton.setOnAction (_ -> this.execute (true));

        final ButtonPanel lowerButtonPanel = new ButtonPanel (Orientation.VERTICAL);
        this.processingButton = setupButton (lowerButtonPanel, "Process", "@IDS_MAIN_PROCESSING", "@IDS_MAIN_PROCESSING_TOOLTIP");
        this.processingButton.setOnAction (_ -> this.openProcessing ());
        this.settingsButton = setupButton (lowerButtonPanel, "Settings", "@IDS_MAIN_SETTINGS", "@IDS_MAIN_SETTINGS_TOOLTIP");
        this.settingsButton.setOnAction (_ -> this.openSettings ());

        // -----------------------------------------------------------
        // The switch between multi-samples and projects

        this.modeSwitch = new ModeSwitch (loadIcon ("MultiSamples"), loadIcon ("Projects"), _ -> this.updateMode ());

        // -----------------------------------------------------------
        // Source pane

        this.sourceFolderSelectButton = new Button (Functions.getText ("@IDS_MAIN_SELECT_SOURCE"));
        this.sourceFolderSelectButton.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SELECT_SOURCE_TOOLTIP")));
        this.sourceFolderSelectButton.setOnAction (_ -> this.selectSource ());

        // Batch converts all files of a folder, which is the default; switching it off converts one
        // single picked file and keeps a history of its own
        this.sourceModeChoiceBox = new ChoiceBox<> (FXCollections.observableArrayList (Functions.getText ("@IDS_MAIN_SOURCE_FOLDER"), Functions.getText ("@IDS_MAIN_SOURCE_FILE")));
        this.sourceModeChoiceBox.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SOURCE_BATCH_TOOLTIP")));
        this.sourceModeChoiceBox.setOnAction (_ -> this.toggleBatchMode ());

        this.contentsButton = new Button (Functions.getText ("@IDS_MAIN_CONTENTS"));
        this.contentsButton.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_CONTENTS_TOOLTIP")));
        this.contentsButton.setOnAction (_ -> this.openContents ());
        // Collapse the layout when the contents button is hidden
        this.contentsButton.managedProperty ().bind (this.contentsButton.visibleProperty ());
        this.contentsButton.focusTraversableProperty ().bind (this.contentsButton.visibleProperty ());

        final HBox sourceSelectButtons = new HBox (this.sourceFolderSelectButton, this.contentsButton);
        sourceSelectButtons.getStyleClass ().add ("sourceSelectButtons");

        // Shows how many of the found presets are converted, as long as a selection is active
        this.selectionLabel = new Label ();
        this.clearSelectionButton = new Button (Functions.getText ("@IDS_MAIN_SELECTION_CLEAR"));
        this.clearSelectionButton.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SELECTION_CLEAR_TOOLTIP")));
        this.clearSelectionButton.setOnAction (_ -> this.clearSelection ());
        this.selectionPane = new HBox (this.selectionLabel, this.clearSelectionButton);
        this.selectionPane.getStyleClass ().add ("sourceSelectButtons");
        // Centered below the source path, where it reads as a statement about that path
        this.selectionPane.setAlignment (Pos.CENTER);
        this.selectionPane.setMaxWidth (Double.MAX_VALUE);
        this.selectionPane.managedProperty ().bind (this.selectionPane.visibleProperty ());
        this.selectionLabel.setLabelFor (this.clearSelectionButton);
        this.clearSelectionButton.focusTraversableProperty ().bind (this.selectionPane.visibleProperty ());

        // Any change of the source discards the selection, which addresses the presets by their
        // position in the detection run of exactly that source
        this.sourcePathField.getEditor ().textProperty ().addListener ((_, _, _) -> this.clearSelection ());

        this.sourcePathField.getSelectionModel ().selectedItemProperty ().addListener ((_, _, newVal) -> this.selectTypeFor (newVal));

        final BoxPanel sourceUpperPane = new BoxPanel (Orientation.VERTICAL);
        final TitledSeparator sourceTitle = new TitledSeparator (Functions.getText ("@IDS_MAIN_SOURCE_HEADER"));
        sourceTitle.setLabelFor (this.sourcePathField);
        sourceUpperPane.addComponent (sourceTitle);
        sourceUpperPane.addComponent (new BorderPane (this.sourcePathField, null, sourceSelectButtons, null, this.sourceModeChoiceBox));
        sourceUpperPane.addComponent (this.selectionPane);
        this.sourcePathField.setMaxWidth (Double.MAX_VALUE);
        this.updateSelectionPane ();

        final ReadOnlyIntegerProperty destinationType = this.destinationTypeTabPane.getSelectionModel ().selectedIndexProperty ();
        this.sourceTaskPane = new TaskPane (this.backend.getDetectors (), this::isSourceVisible, destinationType);
        // A selection addresses the sources by their position in the detection run, which changes
        // completely if another source format or another destination type is detected
        this.sourceTaskPane.addSelectionHandler (() -> {
            this.clearSelection ();
            this.updateContentsButton ();
        });
        destinationType.addListener ((_, _, _) -> {
            this.clearSelection ();
            this.updateDestinationType ();
        });
        this.updateContentsButton ();
        final BorderPane sourcePane = new BorderPane ();
        sourcePane.setTop (sourceUpperPane.getPane ());
        sourcePane.setCenter (this.sourceTaskPane.getPane ());

        // -----------------------------------------------------------
        // Destination pane

        final BorderPane destinationFolderPanel = new BorderPane (this.destinationPathField);

        this.destinationFolderSelectButton = new Button (Functions.getText ("@IDS_MAIN_SELECT_DESTINATION"));
        this.destinationFolderSelectButton.setTooltip (new Tooltip (Functions.getText ("@IDS_MAIN_SELECT_DESTINATION_TOOLTIP")));
        this.destinationFolderSelectButton.setOnAction (_ -> this.selectDestinationFolder ());
        destinationFolderPanel.setRight (this.destinationFolderSelectButton);

        final BoxPanel destinationUpperPart = new BoxPanel (Orientation.VERTICAL);
        final TitledSeparator destinationHeader = new TitledSeparator ("@IDS_MAIN_DESTINATION_HEADER");
        destinationHeader.setLabelFor (this.destinationPathField);
        destinationUpperPart.addComponent (destinationHeader);
        destinationUpperPart.addComponent (destinationFolderPanel);
        this.destinationPathField.setMaxWidth (Double.MAX_VALUE);

        this.destinationTaskPane = new TaskPane (this.backend.getCreators (), this::isDestinationVisible, destinationType);
        this.configureDestinationTypePane ();
        final BorderPane destinationPane = new BorderPane ();
        destinationPane.setTop (destinationUpperPart.getPane ());
        destinationPane.setCenter (this.destinationTaskPane.getPane ());
        destinationPane.setBottom (this.destinationTypeTabPane);
        this.destinationTypeTabPane.getStyleClass ().add ("paddingLeftBottomRight");

        // Tie it all together ...
        this.multiSamplesPane = new HBox ();
        this.multiSamplesPane.setFillHeight (true);
        this.multiSamplesPane.getChildren ().addAll (sourcePane, destinationPane);
        HBox.setHgrow (sourcePane, Priority.ALWAYS);
        HBox.setHgrow (destinationPane, Priority.ALWAYS);
        // The preferred width of a combo box is never smaller than its current width. If the panes
        // were sized by their content, each click on a combo box would therefore widen its pane
        sourcePane.setPrefWidth (TaskPane.PANE_WIDTH);
        destinationPane.setPrefWidth (TaskPane.PANE_WIDTH);

        this.projectPane = new ProjectPane (theStage, this.config, this.projectBackend, this);

        final BorderPane buttonColumn = new BorderPane ();
        final Pane upperButtonPane = upperButtonPanel.getPane ();
        final Pane lowerButtonPane = lowerButtonPanel.getPane ();
        upperButtonPane.setMinHeight (300);
        lowerButtonPane.setMinHeight (110);
        buttonColumn.setTop (upperButtonPane);
        buttonColumn.setBottom (lowerButtonPane);

        this.mainPane = new BorderPane ();
        this.mainPane.setCenter (new StackPane (this.multiSamplesPane, this.projectPane.getPane ()));
        // The switch is always in the middle, independent of the height of the buttons above and
        // below
        this.mainPane.setRight (new StackPane (buttonColumn, this.modeSwitch.getPane ()));

        // -----------------------------------------------------------
        // Execution pane

        this.executePane = new BorderPane ();

        // The execution button panel
        final ButtonPanel exButtonPanel = new ButtonPanel (Orientation.VERTICAL);

        this.cancelButton = setupButton (exButtonPanel, "Cancel", "@IDS_EXEC_CANCEL", "@IDS_EXEC_CANCEL_TOOLTIP");
        this.cancelButton.setOnAction (_ -> this.cancelExecution ());
        this.closeButton = setupButton (exButtonPanel, "Close", "@IDS_EXEC_CLOSE", "@IDS_EXEC_CLOSE_TOOLTIP");
        this.closeButton.setOnAction (_ -> this.closeExecution ());

        this.modeSwitch.setMinimumButtonSize (BUTTON_WIDTH, BUTTON_HEIGHT);
        for (final Button button: List.of (this.convertButton, this.analyseButton, this.processingButton, this.settingsButton, this.cancelButton, this.closeButton))
            button.setMinSize (BUTTON_WIDTH, BUTTON_HEIGHT);

        this.executePane.setCenter (this.loggingArea);
        this.executePane.setRight (exButtonPanel.getPane ());
        this.executePane.setVisible (false);

        final StackPane stackPane = new StackPane (this.mainPane, this.executePane);
        this.setCenterNode (createSystemMenuBar (stackPane));

        this.loadConfiguration ();

        this.updateTitle (null);
        if (this.modeSwitch.isProjectMode ())
            this.projectPane.requestSearchFocus ();
        else
            this.sourceTaskPane.requestSearchFocus ();

        this.configureTraversalManager ();

        this.show ();
        fitToScreen (stage);
    }


    private void selectTypeFor (final String newSelectedPath)
    {
        final PathHistory activeSourceHistory = this.getActiveSourceHistory ();
        final Optional<String> type = activeSourceHistory.getType (newSelectedPath);
        if (type.isPresent ())
            this.sourceTaskPane.selectFormat (type.get ());
    }


    /**
     * Show the widgets of the selected mode. Each mode has its own ones, therefore nothing needs to
     * be stored or restored.
     */
    private void updateMode ()
    {
        final boolean isProjectMode = this.modeSwitch.isProjectMode ();
        this.multiSamplesPane.setVisible (!isProjectMode);
        this.projectPane.getPane ().setVisible (isProjectMode);
        // The processing is only for multi-samples
        this.processingButton.setDisable (isProjectMode);
    }


    /**
     * Test if a source format supports the selected destination type.
     *
     * @param index The index of the source format
     * @return True if it is supported
     */
    private boolean isSourceVisible (final int index)
    {
        final int selectedType = this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex ();
        return selectedType != DEST_TYPE_PERFORMANCE && selectedType != DEST_TYPE_PERFORMANCE_LIBRARY || this.backend.getDetectors ().get (index).supportsPerformances ();
    }


    /**
     * Test if a destination format supports the selected destination type.
     *
     * @param index The index of the destination format
     * @return True if it is supported
     */
    private boolean isDestinationVisible (final int index)
    {
        final int selectedType = this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex ();
        final ICreator<?> creator = this.backend.getCreators ().get (index);
        return switch (selectedType)
        {
            case DEST_TYPE_PRESET_LIBRARY -> creator.supportsPresetLibraries ();
            case DEST_TYPE_PERFORMANCE -> creator.supportsPerformances ();
            case DEST_TYPE_PERFORMANCE_LIBRARY -> creator.supportsPerformanceLibraries ();
            // Also if the destination types were not added yet
            default -> true;
        };
    }


    private void configureDestinationTypePane ()
    {
        final ObservableList<Tab> destinationTypeTabs = this.destinationTypeTabPane.getTabs ();

        // Add the preset destination type
        Tab tab = new Tab (Functions.getMessage ("IDS_DEST_TYPE_PRESET"), new BorderPane ());
        tab.setTooltip (new Tooltip (Functions.getMessage ("IDS_DEST_TYPE_PRESET_INFO")));
        tab.setClosable (false);
        destinationTypeTabs.add (tab);

        // Add the preset library destination type
        BoxPanel panel = new BoxPanel (Orientation.VERTICAL);
        this.presetLibraryFilename = panel.createField ("@IDS_COMBINE_LIBRARY_FILENAME");
        tab = new Tab (Functions.getMessage ("IDS_DEST_TYPE_LIBRARY"), panel.getPane ());
        tab.setTooltip (new Tooltip (Functions.getMessage ("IDS_DEST_TYPE_LIBRARY_INFO")));
        tab.setClosable (false);
        destinationTypeTabs.add (tab);

        // Add the performance destination type
        tab = new Tab (Functions.getMessage ("IDS_DEST_TYPE_PERFORMANCE"), new BorderPane ());
        tab.setTooltip (new Tooltip (Functions.getMessage ("IDS_DEST_TYPE_PERFORMANCE_INFO")));
        tab.setClosable (false);
        destinationTypeTabs.add (tab);

        // Add the performance library destination type
        panel = new BoxPanel (Orientation.VERTICAL);
        this.performanceLibraryFilename = panel.createField ("@IDS_COMBINE_LIBRARY_FILENAME");
        tab = new Tab (Functions.getMessage ("IDS_DEST_TYPE_PERFORMANCE_LIBRARY"), panel.getPane ());
        tab.setTooltip (new Tooltip (Functions.getMessage ("IDS_DEST_TYPE_PERFORMANCE_LIBRARY_INFO")));
        tab.setClosable (false);
        destinationTypeTabs.add (tab);
    }


    private void configureTraversalManager ()
    {
        this.traversalManager.add (this.sourceModeChoiceBox);
        this.traversalManager.add (this.sourcePathField);
        this.traversalManager.add (this.sourceFolderSelectButton);
        this.traversalManager.add (this.contentsButton);
        this.traversalManager.add (this.clearSelectionButton);

        this.sourceTaskPane.addTo (this.traversalManager);

        this.traversalManager.add (this.destinationPathField);
        this.traversalManager.add (this.destinationFolderSelectButton);

        this.destinationTaskPane.addTo (this.traversalManager);

        this.traversalManager.add (this.destinationTypeTabPane);
        for (final Tab tab: this.destinationTypeTabPane.getTabs ())
            if (tab.getContent () instanceof final Parent content)
                this.traversalManager.addChildren (content);

        this.projectPane.addTo (this.traversalManager);

        this.traversalManager.add (this.convertButton);
        this.traversalManager.add (this.analyseButton);
        this.modeSwitch.addTo (this.traversalManager);
        this.traversalManager.add (this.processingButton);
        this.traversalManager.add (this.settingsButton);
        this.traversalManager.add (this.cancelButton);
        this.traversalManager.add (this.closeButton);
        this.traversalManager.add (this.loggingArea);

        this.traversalManager.register (this.getStage ());
        TraversalManager.enable (this.traversalManager);
    }


    private void setDarkMode (final boolean isSelected)
    {
        final ObservableList<String> stylesheets = this.scene.getStylesheets ();
        final String stylesheet = this.startPath + "/css/Darkmode.css";
        if (isSelected)
        {
            if (!stylesheets.contains (stylesheet))
            {
                stylesheets.add (stylesheet);
                this.loggingArea.setBlendMode (BlendMode.OVERLAY);
            }
        }
        else
        {
            stylesheets.remove (stylesheet);
            this.loggingArea.setBlendMode (BlendMode.DARKEN);
        }
    }


    /**
     * Put the given content below a menu bar which is marked as the menu bar of the application.
     * macOS builds its application menu - which holds Hide, Hide Others and Quit - from that mark,
     * so without one the standard Command-H and Command-Q shortcuts of the system do nothing at
     * all. The menu bar stays empty, since the application has no menus of its own; macOS shows
     * only its own application menu and the bar takes no space in the window. Every other system
     * draws a menu bar in the window itself, where an empty one would only be a grey strip, so
     * there it is left out.
     *
     * @param content The content of the window
     * @return The content, wrapped in the menu bar if the system uses one
     */
    private static Node createSystemMenuBar (final Node content)
    {
        if (!OperatingSystem.isMacOS ())
            return content;

        final MenuBar menuBar = new MenuBar ();
        menuBar.setUseSystemMenuBar (true);
        return new BorderPane (content, menuBar, null, null, null);
    }


    /**
     * Load configuration settings.
     */
    private void loadConfiguration ()
    {
        // -----------------------------------------------------------
        // Source configuration

        this.sourcePathHistory.load (this.config);
        this.sourceFileHistory.load (this.config);

        this.sourceModeChoiceBox.getSelectionModel ().select (this.config.getBoolean (SOURCE_BATCH_MODE, true) ? 0 : 1);
        final PathHistory activeSourceHistory = this.getActiveSourceHistory ();
        final List<String> sourcePaths = activeSourceHistory.getPaths ();
        this.sourcePathField.getItems ().setAll (sourcePaths);
        this.sourcePathField.setEditable (true);
        SystemShortcuts.keepWorkingIn (this.sourcePathField);
        PathCompletion.install (this.sourcePathField, () -> !this.isBatchMode ());
        if (!sourcePaths.isEmpty ())
        {
            final String selectedPath = sourcePaths.get (0);
            this.sourcePathField.getEditor ().setText (selectedPath);
            this.selectTypeFor (selectedPath);
        }

        for (final IDetector<?> detector: this.backend.getDetectors ())
            detector.getSettings ().loadSettings (this.config);

        // -----------------------------------------------------------
        // Destination Configuration

        this.destinationPathHistory.load (this.config);

        final List<String> destinationPaths = this.destinationPathHistory.getPaths ();
        this.destinationPathField.getItems ().addAll (destinationPaths);
        this.destinationPathField.setEditable (true);
        SystemShortcuts.keepWorkingIn (this.destinationPathField);
        PathCompletion.install (this.destinationPathField, () -> false);
        if (!destinationPaths.isEmpty ())
            this.destinationPathField.getEditor ().setText (destinationPaths.get (0));

        for (final ICreator<?> creator: this.backend.getCreators ())
            creator.getSettings ().loadSettings (this.config);
        final int destinationFormat = this.config.getInteger (DESTINATION_FORMAT, 0);
        this.destinationTaskPane.setSelectedFormat (destinationFormat);

        final int destinationType = this.config.getInteger (DESTINATION_TYPE, DEST_TYPE_PRESET);
        this.destinationTypeTabPane.getSelectionModel ().select (destinationType);
        // The listener is not called if the selection did not change
        this.updateDestinationType ();

        this.presetLibraryFilename.setText (this.config.getProperty (PRESET_LIBRARY_FILENAME, ""));
        this.performanceLibraryFilename.setText (this.config.getProperty (PERFORMANCE_LIBRARY_FILENAME, ""));

        // -----------------------------------------------------------
        // Processing

        this.detectSettings.enableProcessing = this.config.getBoolean (PROCESSING_ENABLE, false);
        this.detectSettings.enableNormalize = this.config.getBoolean (PROCESSING_ENABLE_NORMALIZE, false);
        this.detectSettings.enableMakeMono = this.config.getBoolean (PROCESSING_MAKE_MONO, false);
        this.detectSettings.enableTrimSample = this.config.getBoolean (PROCESSING_ENABLE_TRIM_SAMPLE, false);
        this.detectSettings.maxNumberOfSamples = this.config.getInteger (PROCESSING_MAX_NUMBER_OF_SAMPLES, -1);
        this.detectSettings.reduceBitDepth = this.config.getInteger (PROCESSING_REDUCE_BIT_DEPTH, 0);
        this.detectSettings.reduceFrequency = this.config.getInteger (PROCESSING_REDUCE_FREQUENCY, 0);
        this.detectSettings.alwaysResample = this.config.getBoolean (PROCESSING_ALWAYS_RESAMPLE, false);
        this.detectSettings.loopCrossfades = this.config.getInteger (PROCESSING_LOOP_CROSSFADES, 0);
        this.detectSettings.snapLoopsToZero = this.config.getBoolean (PROCESSING_SNAP_LOOPS, false);
        this.detectSettings.unrollLoops = this.config.getBoolean (PROCESSING_UNROLL_LOOPS, false);
        this.detectSettings.crossfadeClicking = this.config.getBoolean (PROCESSING_CROSSFADE_CLICKING, false);
        this.detectSettings.transposeSemitones = this.config.getInteger (PROCESSING_TRANSPOSE, 0);
        this.detectSettings.transposeToPitch = this.config.getBoolean (PROCESSING_TRANSPOSE_TO_PITCH, false);

        // -----------------------------------------------------------
        // Options

        this.detectSettings.createFolderStructure = this.config.getBoolean (DESTINATION_CREATE_FOLDER_STRUCTURE, true);
        this.detectSettings.createCategoryFolders = this.config.getBoolean (DESTINATION_CREATE_CATEGORY_FOLDERS, false);
        this.addNewFiles = this.config.getBoolean (DESTINATION_ADD_NEW_FILES, false);
        this.detectSettings.logAnalysisDetails = this.config.getBoolean (ANALYSIS_DETAILS, false);
        this.detectSettings.checkSamplePitch = this.config.getBoolean (CHECK_SAMPLE_PITCH, false);
        this.detectSettings.checkLoopClicks = this.config.getBoolean (CHECK_LOOP_CLICKS, false);
        this.enableDarkMode = this.config.getBoolean (ENABLE_DARK_MODE, false);

        this.setDarkMode (this.enableDarkMode);

        // -----------------------------------------------------------
        // Projects

        this.projectPane.loadConfiguration ();
        this.modeSwitch.setProjectMode (MODE_PROJECT.equals (this.config.getProperty (MODE)));
        // The switch does not report anything if the selection did not change
        this.updateMode ();
    }


    /**
     * Save the configuration.
     */
    private void saveConfiguration ()
    {
        updateHistory (this.getActiveSourceHistory (), this.getSourcePath (), this.sourceTaskPane.getSelectedFormatName ());
        this.sourcePathHistory.save (this.config);
        this.sourceFileHistory.save (this.config);
        this.config.setBoolean (SOURCE_BATCH_MODE, this.isBatchMode ());

        updateHistory (this.destinationPathHistory, this.destinationPathField.getEditor ().getText (), "");
        this.destinationPathHistory.save (this.config);

        for (final IDetector<?> detector: this.backend.getDetectors ())
            detector.getSettings ().saveSettings (this.config);
        for (final ICreator<?> creator: this.backend.getCreators ())
            creator.getSettings ().saveSettings (this.config);

        final int destinationSelectedIndex = this.destinationTaskPane.getSelectedFormatIndex ();
        this.config.setInteger (DESTINATION_FORMAT, destinationSelectedIndex);

        final int destinationTypeSelectedIndex = this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex ();
        this.config.setInteger (DESTINATION_TYPE, destinationTypeSelectedIndex);

        this.config.setProperty (PRESET_LIBRARY_FILENAME, this.presetLibraryFilename.getText ());
        this.config.setProperty (PERFORMANCE_LIBRARY_FILENAME, this.performanceLibraryFilename.getText ());

        // -----------------------------------------------------------
        // Processing

        this.config.setBoolean (PROCESSING_ENABLE, this.detectSettings.enableProcessing);
        this.config.setBoolean (PROCESSING_ENABLE_NORMALIZE, this.detectSettings.enableNormalize);
        this.config.setBoolean (PROCESSING_MAKE_MONO, this.detectSettings.enableMakeMono);
        this.config.setBoolean (PROCESSING_ENABLE_TRIM_SAMPLE, this.detectSettings.enableTrimSample);
        this.config.setInteger (PROCESSING_MAX_NUMBER_OF_SAMPLES, this.detectSettings.maxNumberOfSamples);
        this.config.setInteger (PROCESSING_REDUCE_BIT_DEPTH, this.detectSettings.reduceBitDepth);
        this.config.setInteger (PROCESSING_REDUCE_FREQUENCY, this.detectSettings.reduceFrequency);
        this.config.setBoolean (PROCESSING_ALWAYS_RESAMPLE, this.detectSettings.alwaysResample);
        this.config.setInteger (PROCESSING_LOOP_CROSSFADES, this.detectSettings.loopCrossfades);
        this.config.setBoolean (PROCESSING_SNAP_LOOPS, this.detectSettings.snapLoopsToZero);
        this.config.setBoolean (PROCESSING_UNROLL_LOOPS, this.detectSettings.unrollLoops);
        this.config.setBoolean (PROCESSING_CROSSFADE_CLICKING, this.detectSettings.crossfadeClicking);
        this.config.setInteger (PROCESSING_TRANSPOSE, this.detectSettings.transposeSemitones);
        this.config.setBoolean (PROCESSING_TRANSPOSE_TO_PITCH, this.detectSettings.transposeToPitch);

        // -----------------------------------------------------------
        // Options

        this.config.setBoolean (DESTINATION_CREATE_FOLDER_STRUCTURE, this.detectSettings.createFolderStructure);
        this.config.setBoolean (DESTINATION_CREATE_CATEGORY_FOLDERS, this.detectSettings.createCategoryFolders);
        this.config.setBoolean (DESTINATION_ADD_NEW_FILES, this.addNewFiles);
        this.config.setBoolean (ANALYSIS_DETAILS, this.detectSettings.logAnalysisDetails);
        this.config.setBoolean (CHECK_SAMPLE_PITCH, this.detectSettings.checkSamplePitch);
        this.config.setBoolean (CHECK_LOOP_CLICKS, this.detectSettings.checkLoopClicks);
        this.config.setBoolean (ENABLE_DARK_MODE, this.enableDarkMode);

        // -----------------------------------------------------------
        // Projects

        this.projectPane.saveConfiguration ();
        this.config.setProperty (MODE, this.modeSwitch.isProjectMode () ? MODE_PROJECT : MODE_MULTI_SAMPLE);
    }


    /**
     * Fit the shown window into the visible area of its screen. The window opens with the preferred
     * size of its content, which exceeds smaller screens (e.g. 1366x768 pixels), and its minimum
     * size of 1280x840 pixels prevents that it is resized to fit such a screen. The minimum size
     * and the size are therefore limited to the screen and the window is moved onto it.
     *
     * @param stage The shown window
     */
    private static void fitToScreen (final Stage stage)
    {
        final Rectangle2D screenBounds = getScreenBounds (stage);
        stage.setMinWidth (Math.min (stage.getMinWidth (), screenBounds.getWidth ()));
        stage.setMinHeight (Math.min (stage.getMinHeight (), screenBounds.getHeight ()));
        if (stage.isMaximized ())
            return;

        final double width = Math.min (stage.getWidth (), screenBounds.getWidth ());
        final double height = Math.min (stage.getHeight (), screenBounds.getHeight ());
        stage.setWidth (width);
        stage.setHeight (height);
        stage.setX (Math.clamp (stage.getX (), screenBounds.getMinX (), Math.max (screenBounds.getMinX (), screenBounds.getMaxX () - width)));
        stage.setY (Math.clamp (stage.getY (), screenBounds.getMinY (), Math.max (screenBounds.getMinY (), screenBounds.getMaxY () - height)));
    }


    /**
     * Get the visible area of the screen on which the window is shown, the primary screen if it is
     * on none.
     *
     * @param stage The shown window
     * @return The visible area of the screen
     */
    private static Rectangle2D getScreenBounds (final Stage stage)
    {
        final List<Screen> screens = Screen.getScreensForRectangle (stage.getX (), stage.getY (), stage.getWidth (), stage.getHeight ());
        return (screens.isEmpty () ? Screen.getPrimary () : screens.get (0)).getVisualBounds ();
    }


    /** {@inheritDoc} */
    @Override
    public void exit ()
    {
        try
        {
            for (final IDetector<?> detector: this.backend.getDetectors ())
                detector.shutdown ();
            this.projectBackend.cancel ();
            this.projectExecutor.shutdown ();

            this.saveConfiguration ();
            super.exit ();
        }
        catch (final RuntimeException ex)
        {
            Functions.error ("@IDS_ERR_COULD_NOT_STORE_CONFIG", ex);
        }

        Platform.exit ();
    }


    /**
     * Open the settings dialog.
     */
    private void openSettings ()
    {
        this.settingsDialog.createFolderStructureCheckbox.setSelected (this.detectSettings.createFolderStructure);
        this.settingsDialog.createCategoryFoldersCheckbox.setSelected (this.detectSettings.createCategoryFolders);
        this.settingsDialog.addNewFilesCheckbox.setSelected (this.addNewFiles);
        this.settingsDialog.analysisDetailsCheckbox.setSelected (this.detectSettings.logAnalysisDetails);
        this.settingsDialog.checkSamplePitchCheckbox.setSelected (this.detectSettings.checkSamplePitch);
        this.settingsDialog.checkLoopClicksCheckbox.setSelected (this.detectSettings.checkLoopClicks);
        this.settingsDialog.enableDarkModeCheckbox.setSelected (this.enableDarkMode);

        this.settingsDialog.display ().thenAccept (result -> {
            if (result.booleanValue ())
            {
                this.detectSettings.createFolderStructure = this.settingsDialog.createFolderStructureCheckbox.isSelected ();
                this.detectSettings.createCategoryFolders = this.settingsDialog.createCategoryFoldersCheckbox.isSelected ();
                this.addNewFiles = this.settingsDialog.addNewFilesCheckbox.isSelected ();
                this.detectSettings.logAnalysisDetails = this.settingsDialog.analysisDetailsCheckbox.isSelected ();
                this.detectSettings.checkSamplePitch = this.settingsDialog.checkSamplePitchCheckbox.isSelected ();
                this.detectSettings.checkLoopClicks = this.settingsDialog.checkLoopClicksCheckbox.isSelected ();
                this.enableDarkMode = this.settingsDialog.enableDarkModeCheckbox.isSelected ();

                this.setDarkMode (this.enableDarkMode);
            }
        });
    }


    /**
     * Open the processing dialog.
     */
    private void openProcessing ()
    {
        this.processingDialog.enableProcessingCheckbox.setSelected (this.detectSettings.enableProcessing);
        this.processingDialog.normalizeCheckbox.setSelected (this.detectSettings.enableNormalize);
        this.processingDialog.makeMonoCheckbox.setSelected (this.detectSettings.enableMakeMono);
        this.processingDialog.trimSample.setSelected (this.detectSettings.enableTrimSample);
        this.processingDialog.maxSamplesField.setText (this.detectSettings.maxNumberOfSamples < 0 ? "" : Integer.toString (this.detectSettings.maxNumberOfSamples));
        this.processingDialog.selectBitDepth (this.detectSettings.reduceBitDepth);
        this.processingDialog.selectFrequency (this.detectSettings.reduceFrequency);
        this.processingDialog.alwaysResampleCheckbox.setSelected (this.detectSettings.alwaysResample);
        this.processingDialog.selectLoopCrossfades (this.detectSettings.loopCrossfades);
        this.processingDialog.snapLoopsCheckbox.setSelected (this.detectSettings.snapLoopsToZero);
        this.processingDialog.unrollLoopsCheckbox.setSelected (this.detectSettings.unrollLoops);
        this.processingDialog.crossfadeClickingCheckbox.setSelected (this.detectSettings.crossfadeClicking);
        this.processingDialog.selectTranspose (this.detectSettings.transposeSemitones, this.detectSettings.transposeToPitch);

        this.processingDialog.display ().thenAccept (result -> {
            if (result.booleanValue ())
            {
                this.detectSettings.enableProcessing = this.processingDialog.enableProcessingCheckbox.isSelected ();
                this.detectSettings.enableNormalize = this.processingDialog.normalizeCheckbox.isSelected ();
                this.detectSettings.enableMakeMono = this.processingDialog.makeMonoCheckbox.isSelected ();
                this.detectSettings.enableTrimSample = this.processingDialog.trimSample.isSelected ();
                final String maxNumberText = this.processingDialog.maxSamplesField.getText ();
                this.detectSettings.maxNumberOfSamples = maxNumberText.isEmpty () || maxNumberText.isBlank () ? -1 : Integer.parseInt (maxNumberText);
                this.detectSettings.reduceBitDepth = this.processingDialog.getBitDepth ();
                this.detectSettings.reduceFrequency = this.processingDialog.getFrequency ();
                this.detectSettings.alwaysResample = this.processingDialog.alwaysResampleCheckbox.isSelected ();
                this.detectSettings.loopCrossfades = this.processingDialog.getLoopCrossfades ();
                this.detectSettings.snapLoopsToZero = this.processingDialog.snapLoopsCheckbox.isSelected ();
                this.detectSettings.unrollLoops = this.processingDialog.unrollLoopsCheckbox.isSelected ();
                this.detectSettings.crossfadeClicking = this.processingDialog.crossfadeClickingCheckbox.isSelected ();
                this.detectSettings.transposeSemitones = this.processingDialog.getTranspose ();
                this.detectSettings.transposeToPitch = this.processingDialog.isTransposeToPitch ();
            }
        });
    }


    /**
     * Execute the conversion.
     *
     * @param onlyAnalyse Do not create output files if true
     */
    private void execute (final boolean onlyAnalyse)
    {
        if (this.modeSwitch.isProjectMode ())
        {
            this.executeProject (onlyAnalyse);
            return;
        }

        if (!this.verifyFolders ())
            return;

        final int selectedDetector = this.sourceTaskPane.getSelectedFormatIndex ();
        final int selectedCreator = this.destinationTaskPane.getSelectedFormatIndex ();
        if (selectedDetector < 0)
        {
            Functions.message ("@IDS_NOTIFY_SELECT_SOURCE_FORMAT");
            return;
        }
        if (selectedCreator < 0)
        {
            Functions.message ("@IDS_NOTIFY_SELECT_DESTINATION_FORMAT");
            return;
        }
        final IDetector<?> detector = this.backend.getDetectors ().get (selectedDetector);
        final ICreator<?> creator = this.backend.getCreators ().get (selectedCreator);
        if (!detector.getSettings ().checkSettingsUI (this) || !creator.getSettings ().checkSettingsUI (this) || this.detectSettings.enableProcessing && !creator.checkProcessingCompatibility (this.detectSettings))
            return;

        this.clearLog (this.detectSettings.outputFolder);

        this.mainPane.setVisible (false);
        this.executePane.setVisible (true);

        final int selectedType = this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex ();
        final boolean detectPerformances = selectedType == DEST_TYPE_PERFORMANCE || selectedType == DEST_TYPE_PERFORMANCE_LIBRARY;

        this.detectSettings.libraryName = (detectPerformances ? this.performanceLibraryFilename : this.presetLibraryFilename).getText ().trim ();
        this.detectSettings.wantsMultipleFiles = detectPerformances ? this.wantsMultiplePerformanceFiles () : this.wantsMultiplePresetFiles ();
        Platform.runLater (() -> this.backend.detect (detector, creator, this.detectSettings, detectPerformances, onlyAnalyse));
    }


    /**
     * Execute the conversion of one or more projects.
     *
     * @param onlyAnalyse Do not create output files if true
     */
    private void executeProject (final boolean onlyAnalyse)
    {
        final Optional<ProjectSettings> settingsOpt = this.projectPane.createSettings (this.detectSettings.createFolderStructure, this.addNewFiles, onlyAnalyse);
        if (settingsOpt.isEmpty ())
            return;

        final ProjectSettings settings = settingsOpt.get ();
        this.clearLog (settings.outputFolder ());

        this.mainPane.setVisible (false);
        this.executePane.setVisible (true);

        this.updateButtonStates (false);
        this.projectExecutor.execute (() -> {
            try
            {
                this.projectBackend.convert (settings, MainFrame::confirmOverwrite);
            }
            finally
            {
                Platform.runLater (this::scrollToEndOfLog);
                this.updateButtonStates (true);
            }
        });
    }


    /**
     * Ask the user if already existing projects should be overwritten. Called from the background
     * thread of the conversion, which waits for the answer.
     *
     * @param numberOfProjects The number of projects which already exist
     * @return True to overwrite them
     */
    private static boolean confirmOverwrite (final int numberOfProjects)
    {
        final String message = numberOfProjects == 1 ? Functions.getMessage ("IDS_NOTIFY_OVERWRITE") : Functions.getMessage ("IDS_NOTIFY_OVERWRITE_SEVERAL", Integer.toString (numberOfProjects));
        final CompletableFuture<Boolean> answer = new CompletableFuture<> ();
        Platform.runLater (() -> {
            boolean isConfirmed = false;
            try
            {
                isConfirmed = Functions.yesOrNo (message);
            }
            finally
            {
                answer.complete (Boolean.valueOf (isConfirmed));
            }
        });
        return answer.join ().booleanValue ();
    }


    /**
     * Detect all sources of the source and show them for selection, so that only some of them can
     * be converted. No files are written.
     */
    private void openContents ()
    {
        // The source is required but the output folder is not, since nothing is written. The
        // source is read exactly as the conversion reads it: a folder in batch mode and the one
        // picked file otherwise
        if (!this.applySourcePath ())
            return;

        final int selectedDetector = this.sourceTaskPane.getSelectedFormatIndex ();
        if (selectedDetector < 0)
        {
            Functions.message ("@IDS_NOTIFY_SELECT_SOURCE_FORMAT");
            return;
        }
        final IDetector<?> detector = this.backend.getDetectors ().get (selectedDetector);
        if (!detector.getSettings ().checkSettingsUI (this))
            return;

        this.loggingArea.clear ();
        this.loggingArea.autoScrollToTailProperty ().set (true);
        this.mainPane.setVisible (false);
        this.executePane.setVisible (true);
        this.isContentsRun = true;

        final int selectedType = this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex ();
        final boolean detectPerformances = selectedType == DEST_TYPE_PERFORMANCE || selectedType == DEST_TYPE_PERFORMANCE_LIBRARY;

        // Remember what is read, so that a preset can be read again to listen to it
        this.contentsDetector = detector;
        this.contentsDetectPerformances = detectPerformances;
        this.clearAuditionCache ();

        Platform.runLater (() -> this.backend.detectContents (detector, this.detectSettings, detectPerformances));
    }


    /**
     * Show the sources which were found by the contents run for selection.
     */
    private void showContentsDialog ()
    {
        this.closeExecution ();

        final List<ContentsEntry> entries = this.backend.getContentsEntries ();
        if (entries.isEmpty ())
        {
            Functions.message ("@IDS_NOTIFY_CONTENTS_NOTHING_FOUND");
            return;
        }

        this.contentsDialog.setEntries (entries, this::readAuditionSource);
        this.contentsDialog.display ().thenAccept (result -> {
            this.contentsDialog.stopAudition ();
            this.clearAuditionCache ();
            if (!result.booleanValue ())
                return;
            this.detectSettings.selectedSources.clear ();
            // Selecting everything is the same as having no selection at all
            if (!this.contentsDialog.areAllSelected ())
                for (final ContentsEntry entry: this.contentsDialog.getSelectedEntries ())
                    this.detectSettings.selectedSources.computeIfAbsent (entry.getSourceFile (), _ -> new HashSet<> ()).add (Integer.valueOf (entry.getIndexInFile ()));
            this.numberOfSelectedSources = this.contentsDialog.getSelectedEntries ().size ();
            this.numberOfFoundSources = entries.size ();
            this.updateSelectionPane ();
        });
    }


    /**
     * Read the source of one entry of the contents dialog again, so that it can be listened to. The
     * entries only hold the information to display, since keeping all sources of e.g. a disk image
     * would need far too much memory. Called from a background thread of the dialog.
     *
     * @param entry The entry to read
     * @return The source, null if it could not be read
     */
    private synchronized IMultisampleSource readAuditionSource (final ContentsEntry entry)
    {
        if (entry.equals (this.auditionEntry))
            return this.auditionSource;
        if (this.contentsDetector == null)
            return null;

        // The detector reports everything it reads, which would end up in a message dialog since
        // the log is not shown while the contents dialog is
        this.isLoggingSuppressed = true;
        final Optional<IMultisampleSource> source;
        try
        {
            source = this.contentsDetector.readSource (this.detectSettings.sourceFolder, entry.getSourceFile (), entry.getIndexInFile (), this.contentsDetectPerformances);
        }
        finally
        {
            this.isLoggingSuppressed = false;
        }

        this.auditionEntry = entry;
        this.auditionSource = source.orElse (null);
        return this.auditionSource;
    }


    /**
     * Forget the source which was listened to last, so that its samples can be freed.
     */
    private synchronized void clearAuditionCache ()
    {
        this.auditionEntry = null;
        this.auditionSource = null;
    }


    /**
     * Show the contents button as soon as a source format is chosen. It is useful for every format:
     * a bank or a disk image is broken down into its presets, and a folder of files which each hold
     * one preset is listed with the names of the presets - which are not necessarily the names of
     * their files - their zones, key ranges and categories, all of which can be listened to.
     */
    private void updateContentsButton ()
    {
        this.contentsButton.setVisible (this.sourceTaskPane.getSelectedFormatIndex () >= 0);
    }


    /**
     * Inform the settings of all creators about the selected destination type.
     */
    private void updateDestinationType ()
    {
        final int selectedType = this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex ();
        final boolean isLibrary = selectedType == DEST_TYPE_PRESET_LIBRARY || selectedType == DEST_TYPE_PERFORMANCE_LIBRARY;
        final boolean isPerformance = selectedType == DEST_TYPE_PERFORMANCE || selectedType == DEST_TYPE_PERFORMANCE_LIBRARY;
        for (final ICreator<?> creator: this.backend.getCreators ())
            creator.getSettings ().setDestinationType (isLibrary, isPerformance);
    }


    /**
     * Discard the selection of presets and convert everything of the source again.
     */
    private void clearSelection ()
    {
        if (this.detectSettings.selectedSources.isEmpty ())
            return;
        this.detectSettings.selectedSources.clear ();
        this.numberOfSelectedSources = 0;
        this.updateSelectionPane ();
    }


    /**
     * Show how many of the found presets the conversion is narrowed down to, if it is.
     */
    private void updateSelectionPane ()
    {
        this.selectionPane.setVisible (!this.detectSettings.selectedSources.isEmpty ());
        if (this.detectSettings.selectedSources.isEmpty ())
            return;
        final String text = Functions.getMessage ("IDS_MAIN_SELECTION_PRESETS", Integer.toString (this.numberOfSelectedSources), Integer.toString (this.numberOfFoundSources));
        this.selectionLabel.setText (text);
        this.selectionPane.setAccessibleText (text);
    }


    /**
     * Cancel button was pressed.
     */
    private void cancelExecution ()
    {
        if (this.modeSwitch.isProjectMode ())
            this.projectBackend.cancel ();
        else
            this.backend.cancelExecution ();
    }


    /**
     * Close button was pressed.
     */
    private void closeExecution ()
    {
        this.mainPane.setVisible (true);
        this.executePane.setVisible (false);
    }


    /**
     * Set and check folder for existence.
     *
     * @return True if OK
     */
    private boolean verifyFolders ()
    {
        if (!this.applySourcePath ())
            return false;
        updateHistory (this.getActiveSourceHistory (), this.getSourcePath (), this.sourceTaskPane.getSelectedFormatName ());

        // Check output folder
        this.detectSettings.outputFolder = new File (this.destinationPathField.getEditor ().getText ());
        if (!this.detectSettings.outputFolder.exists () && !this.detectSettings.outputFolder.mkdirs ())
        {
            Functions.message ("@IDS_NOTIFY_FOLDER_COULD_NOT_BE_CREATED", this.detectSettings.outputFolder.getAbsolutePath ());
            this.destinationPathField.requestFocus ();
            return false;
        }
        if (!this.detectSettings.outputFolder.isDirectory ())
        {
            Functions.message ("@IDS_NOTIFY_FOLDER_DESTINATION_NOT_A_FOLDER", this.detectSettings.outputFolder.getAbsolutePath ());
            this.destinationPathField.requestFocus ();
            return false;
        }
        updateHistory (this.destinationPathHistory, this.detectSettings.outputFolder.getAbsolutePath (), "");

        // Output folder must be empty or add new must be active
        return this.addNewFiles || this.isEmptyFolder (this.detectSettings.outputFolder.getPath ());
    }


    /**
     * Take the entered source over into the detection settings. A file can be entered as well -
     * which is what switching Batch off does - and is then the only file to convert.
     *
     * @return True if the source exists
     */
    private boolean applySourcePath ()
    {
        final File sourcePath = new File (this.getSourcePath ());
        this.detectSettings.sourceFiles.clear ();
        if (sourcePath.isFile ())
        {
            this.detectSettings.sourceFolder = sourcePath.getAbsoluteFile ().getParentFile ();
            this.detectSettings.sourceFiles.add (sourcePath.getAbsoluteFile ());
            return true;
        }
        if (!sourcePath.isDirectory ())
        {
            Functions.message ("@IDS_NOTIFY_SOURCE_DOES_NOT_EXIST", sourcePath.getAbsolutePath ());
            this.sourcePathField.requestFocus ();
            return false;
        }
        this.detectSettings.sourceFolder = sourcePath;
        return true;
    }


    private String getSourcePath ()
    {
        return this.sourcePathField.getEditor ().getText ();
    }


    /**
     * Get the path history of the mode which is currently active.
     *
     * @return The folder history in batch mode and the single file history otherwise
     */
    private PathHistory getActiveSourceHistory ()
    {
        return this.isBatchMode () ? this.sourcePathHistory : this.sourceFileHistory;
    }


    private boolean isBatchMode ()
    {
        return this.sourceModeChoiceBox.getSelectionModel ().getSelectedIndex () == 0;
    }


    private boolean wantsMultiplePresetFiles ()
    {
        return this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex () == DEST_TYPE_PRESET_LIBRARY;
    }


    private boolean wantsMultiplePerformanceFiles ()
    {
        return this.destinationTypeTabPane.getSelectionModel ().getSelectedIndex () == DEST_TYPE_PERFORMANCE_LIBRARY;
    }


    /**
     * Clear the logging area and create a new log file.
     *
     * @param outputFolder The folder in which to create the log file
     */
    private void clearLog (final File outputFolder)
    {
        this.loggingArea.clear ();
        this.loggingArea.autoScrollToTailProperty ().set (true);

        try
        {
            this.logWriter = new FileWriter (new File (outputFolder, "ConvertWithMoss.log"));
        }
        catch (final IOException ex)
        {
            this.logger.error (Functions.getMessage ("@IDS_NOTIFY_ERR_NO_LOG_FILE", ex.getLocalizedMessage ()));
            this.logWriter = null;
        }
    }


    /** {@inheritDoc} */
    @Override
    public void log (final String messageID, final String... replaceStrings)
    {
        this.logText (Functions.getMessage (messageID, replaceStrings));
    }


    /** {@inheritDoc} */
    @Override
    public void logText (final String text)
    {
        if (this.isLoggingSuppressed)
        {
            this.logToFile (text);
            return;
        }

        final boolean combine = this.combineWithPreviousMessage;
        this.combineWithPreviousMessage = !text.endsWith ("\n");
        if (this.executePane.isVisible ())
            this.logger.info (text, combine);
        else
            Functions.message (text);
        this.logToFile (text);
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final String messageID, final String... replaceStrings)
    {
        this.logErrorText (Functions.getMessage (messageID, replaceStrings));
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final String messageID, final Throwable throwable)
    {
        throwable.printStackTrace ();
        this.logErrorText (Functions.getMessage (messageID, throwable));
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final Throwable throwable)
    {
        this.logError (throwable, true);
    }


    /** {@inheritDoc} */
    @Override
    public void logError (final Throwable throwable, final boolean logExceptionStack)
    {
        String message = throwable.getMessage ();
        if (message == null)
            message = throwable.getClass ().getName ();
        if (logExceptionStack)
        {
            final StringBuilder sb = new StringBuilder (message).append ('\n');
            final StringWriter sw = new StringWriter ();
            final PrintWriter pw = new PrintWriter (sw);
            throwable.printStackTrace (pw);
            sb.append (sw.toString ()).append ('\n');
            message = sb.toString ();
        }
        this.logErrorText (message);
    }


    private void logErrorText (final String message)
    {
        if (this.isLoggingSuppressed)
        {
            this.logToFile (message);
            return;
        }

        if (this.executePane.isVisible ())
            this.logger.error (message);
        else
            Functions.error (message, null);
        this.logToFile (message);
    }


    private void logToFile (final String message)
    {
        if (this.logWriter != null)
            try
            {
                this.logWriter.append (message);
            }
            catch (final IOException _)
            {
                // Ignore
            }
    }


    /** {@inheritDoc} */
    @Override
    public void updateButtonStates (final boolean canClose)
    {
        Platform.runLater (() -> {

            this.cancelButton.setDisable (canClose);
            this.closeButton.setDisable (!canClose);
            if (!this.cancelButton.isDisabled ())
            {
                this.cancelButton.setDefaultButton (true);
                this.cancelButton.requestFocus ();
                this.loggingArea.setAccessibleText (Functions.getMessage ("IDS_NOTIFY_PROCESSING"));
            }
            else
            {
                this.closeButton.setDefaultButton (true);
                this.closeButton.requestFocus ();
                this.loggingArea.setAccessibleText (Functions.getMessage ("IDS_NOTIFY_FINISHED"));
            }

            if (canClose && this.logWriter != null)
            {
                try
                {
                    this.logWriter.close ();
                }
                catch (final IOException _)
                {
                    // Ignore
                }
                this.logWriter = null;
            }

        });
    }


    /**
     * Select the source, which is a folder in batch mode and a single file otherwise.
     */
    private void selectSource ()
    {
        if (this.isBatchMode ())
            this.selectSourceFolder ();
        else
            this.selectSourceFile ();
    }


    private void selectSourceFolder ()
    {
        this.setActiveSourcePath ();
        final Optional<File> file = Functions.getFolderFromUser (this.getStage (), this.config, "@IDS_MAIN_SELECT_SOURCE_HEADER");
        if (file.isEmpty ())
            return;
        this.sourcePathField.getEditor ().setText (file.get ().getAbsolutePath ());
    }


    private void selectSourceFile ()
    {
        this.setActiveSourcePath ();
        final Optional<File> file = SourceFileSelector.selectFile (this.getStage (), this.config, this.sourceTaskPane);
        if (file.isPresent ())
            this.sourcePathField.getEditor ().setText (file.get ().getAbsolutePath ());
    }


    /**
     * Switch between converting all files of a folder and converting one single file. Each mode has
     * a path history of its own, which is exchanged here.
     */
    private void toggleBatchMode ()
    {
        final boolean isBatchMode = this.isBatchMode ();
        // The entered path belongs to the mode which is being left
        updateHistory (isBatchMode ? this.sourceFileHistory : this.sourcePathHistory, this.getSourcePath (), this.sourceTaskPane.getSelectedFormatName ());

        final PathHistory history = isBatchMode ? this.sourcePathHistory : this.sourceFileHistory;
        final List<String> paths = history.getPaths ();
        this.sourcePathField.getItems ().setAll (paths);
        this.sourcePathField.getEditor ().setText (paths.isEmpty () ? "" : paths.get (0));
        this.clearSelection ();
    }


    /**
     * Set the folder of the currently entered source path as the folder to open the selection
     * dialogs in. The parent folder is used if a file is currently entered.
     */
    private void setActiveSourcePath ()
    {
        File currentSourcePath = new File (this.getSourcePath ());
        if (currentSourcePath.isFile ())
            currentSourcePath = currentSourcePath.getAbsoluteFile ().getParentFile ();
        if (currentSourcePath != null && currentSourcePath.isDirectory ())
            this.config.setActivePath (currentSourcePath);
    }


    private void selectDestinationFolder ()
    {
        final File currentDestinationPath = new File (this.destinationPathField.getEditor ().getText ());
        if (currentDestinationPath.exists () && currentDestinationPath.isDirectory ())
            this.config.setActivePath (currentDestinationPath);
        final Optional<File> file = Functions.getFolderFromUser (this.getStage (), this.config, "@IDS_MAIN_SELECT_DESTINATION_HEADER");
        if (file.isPresent ())
            this.destinationPathField.getEditor ().setText (file.get ().getAbsolutePath ());
    }


    /** {@inheritDoc} */
    @Override
    public void finished (final boolean cancelled)
    {
        if (this.isContentsRun)
        {
            this.isContentsRun = false;
            this.updateButtonStates (true);
            if (!cancelled)
                Platform.runLater (this::showContentsDialog);
            return;
        }

        // Creates libraries if requested
        this.backend.finish (cancelled);

        this.scrollToEndOfLog ();
        this.updateButtonStates (true);
    }


    /**
     * Workaround to always scroll fully to the end of the log.
     */
    private void scrollToEndOfLog ()
    {
        this.loggingArea.autoScrollToTailProperty ().set (false);
        final PauseTransition delay = new PauseTransition (Duration.millis (1000));
        delay.setOnFinished (_ -> this.loggingArea.scrollTo (this.loggingArea.getItems ().size () - 1));
        delay.play ();
    }


    private static Button setupButton (final BasePanel panel, final String iconName, final String labelName, final String mnemonic) throws EndApplicationException
    {
        final Button button = panel.createButton (loadIcon (iconName), labelName, mnemonic);
        button.alignmentProperty ().set (Pos.CENTER_LEFT);
        button.graphicTextGapProperty ().set (12);

        final ImageView image = (ImageView) button.getGraphic ();
        image.setFitWidth (24);
        image.setPreserveRatio (true);

        return button;
    }


    private static Image loadIcon (final String iconName) throws EndApplicationException
    {
        try
        {
            return Functions.iconFor ("de/mossgrabers/convertwithmoss/images/" + iconName + ".png");
        }
        catch (final IOException ex)
        {
            throw new EndApplicationException (ex);
        }
    }


    private static void updateHistory (final PathHistory history, final String item, final String type)
    {
        if (!item.isBlank ())
            history.update (item, type);
    }


    /**
     * Checks if folder is empty. Ignores hidden files/folders (e.g. .DS_Store on macOS and the
     * .Spotlight-V100, .Trashes and .fseventsd folders created on the root of a removable volume)
     * as well as the known Windows system folders, so that the root of a USB stick or external
     * drive is not wrongly reported as non-empty.
     *
     * @param directoryPath Path of folder to check
     * @return True if directory is empty
     */
    private boolean isEmptyFolder (final String directoryPath)
    {
        boolean result = true;
        try (final Stream<Path> paths = Files.list (Path.of (directoryPath)))
        {
            result = paths.filter (path -> {
                // Ignore hidden entries (e.g. macOS .DS_Store and the volume-root
                // .Spotlight-V100, .Trashes, .fseventsd folders) and the known Windows system
                // folders, none of which the user wants to preserve.
                final String name = path.getFileName ().toString ();
                return !name.startsWith (".") && !"Thumbs.db".equals (name) && !"ConvertWithMoss.log".equals (name) && !"System Volume Information".equals (name) && !"$RECYCLE.BIN".equals (name);
            }).count () == 0;
        }
        catch (final IOException _)
        {
            result = false;
        }

        if (!result)
        {
            Functions.message ("@IDS_NOTIFY_FOLDER_MUST_BE_EMPTY");
            this.destinationPathField.requestFocus ();
        }

        return result;
    }
}
