// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.IntPredicate;

import de.mossgrabers.convertwithmoss.core.ICoreTask;
import de.mossgrabers.convertwithmoss.core.settings.ICoreTaskSettings;
import de.mossgrabers.tools.ui.ControlFunctions;
import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.TraversalManager;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MultipleSelectionModel;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;


/**
 * Shows the list of all source or destination formats, a search field to filter them and the
 * settings of the selected format.
 *
 * @author Jürgen Moßgraber
 */
public class TaskPane
{
    /** The minimum width of the pane. */
    public static final double         PANE_WIDTH    = 500;

    private final List<ICoreTask<?>>   tasks;
    private final IntPredicate         filter;
    private final BorderPane           formatPane    = new BorderPane ();
    private final TextField            search        = new TextField ();
    private final StackPane            contentArea   = new StackPane ();
    private final ListView<String>     formatList;
    private final Map<String, Integer> mappedIndices = new HashMap<> ();
    private final List<String>         indices       = new ArrayList<> ();
    private final Map<String, Node>    mappedPanes   = new HashMap<> ();

    private String                     lastSelected  = null;


    /**
     * Constructor.
     *
     * @param tasks The formats to show
     * @param filter Tests if the format with the given index is shown, additionally to the search
     * @param filterDependencies The filter is applied again if one of these changes
     */
    public TaskPane (final List<? extends ICoreTask<?>> tasks, final IntPredicate filter, final Observable... filterDependencies)
    {
        this.tasks = List.copyOf (tasks);
        this.filter = filter;

        final List<String> taskNames = new ArrayList<> ();
        for (int i = 0; i < tasks.size (); i++)
        {
            final ICoreTask<?> task = tasks.get (i);
            String name = task.getName ();
            final String fileEndings = formatFileEndings (task.getFileEndings ());
            if (!fileEndings.isEmpty ())
                name += fileEndings;
            taskNames.add (name);

            final ICoreTaskSettings userInterface = task.getSettings ();
            final ScrollPane scrollPane = new ScrollPane (userInterface.getEditPane ());
            scrollPane.fitToWidthProperty ().set (true);
            scrollPane.fitToHeightProperty ().set (true);

            this.contentArea.getChildren ().add (scrollPane);
            this.mappedPanes.put (name, scrollPane);
            this.mappedIndices.put (name, Integer.valueOf (i));
            this.indices.add (name);
        }

        this.search.setPromptText (Functions.getMessage ("IDS_MAIN_SEARCH_FORMAT"));
        this.search.getStyleClass ().add ("text-field-with-clear");

        final ObservableList<String> observableList = FXCollections.observableList (taskNames);
        final FilteredList<String> filtered = new FilteredList<> (observableList, _ -> true);
        this.formatList = new ListView<> (filtered);
        this.setTooltips ();
        final MultipleSelectionModel<String> selectionModel = this.formatList.getSelectionModel ();

        final Observable [] dependencies = Arrays.copyOf (filterDependencies, filterDependencies.length + 1);
        dependencies[filterDependencies.length] = this.search.textProperty ();
        filtered.predicateProperty ().bind (Bindings.createObjectBinding (() -> f -> this.isVisibleInFilter (this.search.getText (), f), dependencies));

        // Ensure that there is always a selected element (select by value)
        selectionModel.selectedItemProperty ().addListener ((_, _, selected) -> {
            if (selected != null)
            {
                this.lastSelected = selected;
                this.showPane (selected);
            }
        });
        filtered.addListener ((ListChangeListener<String>) _ -> {
            if (filtered.isEmpty ())
                return;
            if (this.lastSelected != null && filtered.contains (this.lastSelected))
                selectionModel.select (this.lastSelected);
            else
                selectionModel.selectFirst ();
        });

        final BorderPane sidebar = new BorderPane ();
        sidebar.setTop (ControlFunctions.addClearButton (this.search, "IDS_MAIN_SEARCH_FORMAT", "text-field-with-clear", "text-field-clear-button"));
        sidebar.setCenter (this.formatList);
        this.formatPane.setLeft (sidebar);
        this.formatPane.setCenter (this.contentArea);
        this.formatPane.getStyleClass ().add ("paddingLeftBottomRight");
        this.formatPane.setMinWidth (PANE_WIDTH);
    }


    /**
     * Get the pane which contains the list of formats and their settings.
     *
     * @return The pane
     */
    public Pane getPane ()
    {
        return this.formatPane;
    }


    /**
     * Get the formats.
     *
     * @return All formats, also the ones which are not visible
     */
    public List<ICoreTask<?>> getTasks ()
    {
        return this.tasks;
    }


    /**
     * Move the focus to the search field.
     */
    public void requestSearchFocus ()
    {
        this.search.requestFocus ();
    }


    /**
     * Add a function which is called if another format is selected.
     *
     * @param handler The function to call
     */
    public void addSelectionHandler (final Runnable handler)
    {
        this.formatList.getSelectionModel ().selectedItemProperty ().addListener ((_, _, _) -> handler.run ());
    }


    /**
     * Add all widgets to the TAB order.
     *
     * @param traversalManager The traversal manager to add them to
     */
    public void addTo (final TraversalManager traversalManager)
    {
        traversalManager.add (this.search);
        traversalManager.add (this.formatList);
        for (final Node content: this.mappedPanes.values ())
        {
            content.focusTraversableProperty ().bind (content.visibleProperty ());
            if (content instanceof final Parent parent)
                traversalManager.addChildren (parent);
        }
    }


    /**
     * Select the format with the given name.
     *
     * @param formatName The name of the format as returned by {@link #getSelectedFormatName ()}
     */
    public void selectFormat (final String formatName)
    {
        final MultipleSelectionModel<String> selectionModel = this.formatList.getSelectionModel ();
        selectionModel.select (formatName);
        Platform.runLater (() -> this.formatList.scrollTo (selectionModel.getSelectedIndex ()));
    }


    private void setTooltips ()
    {
        this.formatList.setCellFactory (_ -> new ListCell<String> ()
        {
            // Install once, reuse
            private final Tooltip tip = new Tooltip ();


            /** {@inheritDoc} */
            @Override
            protected void updateItem (final String item, final boolean empty)
            {

                super.updateItem (item, empty);
                this.setText (empty ? null : item);
                this.tip.setText (empty ? null : item);
                this.setTooltip (empty ? null : this.tip);
            }
        });
    }


    private void showPane (final String selected)
    {
        for (final Entry<String, Node> layer: this.mappedPanes.entrySet ())
            layer.getValue ().setVisible (layer.getKey ().equals (selected));
    }


    /**
     * Set the key of the selected detector/creator.
     *
     * @param sourceFormat The index of the format to select
     */
    public void setSelectedFormat (final int sourceFormat)
    {
        final String name = this.indices.get (Math.clamp (sourceFormat, 0, this.indices.size () - 1));
        final MultipleSelectionModel<String> selectionModel = this.formatList.getSelectionModel ();
        selectionModel.select (name);
        if (selectionModel.getSelectedItem () == null)
            selectionModel.select (0);

        Platform.runLater (() -> this.formatList.scrollTo (selectionModel.getSelectedIndex ()));
    }


    /**
     * Get the key of the selected detector/creator. Takes care of different selection indices due
     * to filtered entries.
     *
     * @return The index if one is selected
     */
    public int getSelectedFormatIndex ()
    {
        final String selectedItem = this.formatList.getSelectionModel ().getSelectedItem ();
        if (selectedItem == null)
            return -1;
        final Integer key = this.mappedIndices.get (selectedItem);
        return key == null ? -1 : key.intValue ();
    }


    /**
     * Get the name of the selected detector/creator.
     *
     * @return The index if one is selected
     */
    public String getSelectedFormatName ()
    {
        final String selectedItem = this.formatList.getSelectionModel ().getSelectedItem ();
        return selectedItem == null ? "" : selectedItem;
    }


    private static String formatFileEndings (final Set<String> fileEndings)
    {
        if (fileEndings.isEmpty ())
            return "";

        final StringBuilder sb = new StringBuilder (" (");
        boolean first = true;
        for (final String ending: fileEndings)
        {
            if (first)
                first = false;
            else
                sb.append (", ");
            sb.append ("*").append (ending);
        }
        return sb.append (')').toString ();
    }


    private boolean isVisibleInFilter (final String filterText, final String itemText)
    {
        if (filterText != null && !filterText.isBlank () && !itemText.toLowerCase ().contains (filterText.toLowerCase ()))
            return false;
        return this.filter.test (this.mappedIndices.get (itemText).intValue ());
    }
}
