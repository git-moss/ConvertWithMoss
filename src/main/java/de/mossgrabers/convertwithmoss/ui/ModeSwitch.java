// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.ui;

import java.util.function.Consumer;

import de.mossgrabers.tools.ui.Functions;
import de.mossgrabers.tools.ui.TraversalManager;
import javafx.geometry.Pos;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;


/**
 * Two connected buttons to switch between the conversion of multi-samples and the conversion of
 * projects. One of them is always selected.
 *
 * @author Jürgen Moßgraber
 */
public class ModeSwitch
{
    private final ToggleGroup  toggleGroup = new ToggleGroup ();
    private final ToggleButton multiSamplesButton;
    private final ToggleButton projectsButton;
    private final VBox         pane;


    /**
     * Constructor. Multi-samples are selected.
     *
     * @param multiSamplesIcon The icon of the multi-samples button
     * @param projectsIcon The icon of the projects button
     * @param changeHandler Called with true if projects were selected and with false if
     *            multi-samples were selected
     */
    public ModeSwitch (final Image multiSamplesIcon, final Image projectsIcon, final Consumer<Boolean> changeHandler)
    {
        this.multiSamplesButton = this.createButton (multiSamplesIcon, "@IDS_MAIN_MODE_MULTI_SAMPLES", "@IDS_MAIN_MODE_MULTI_SAMPLES_TOOLTIP", "mode-switch-top");
        this.projectsButton = this.createButton (projectsIcon, "@IDS_MAIN_MODE_PROJECTS", "@IDS_MAIN_MODE_PROJECTS_TOOLTIP", "mode-switch-bottom");
        this.multiSamplesButton.setSelected (true);
        this.projectsButton.selectedProperty ().addListener ((_, _, isSelected) -> changeHandler.accept (isSelected));

        this.pane = new VBox (this.multiSamplesButton, this.projectsButton);
        this.pane.getStyleClass ().add ("mode-switch");
        // Do not cover the space above and below of the buttons
        this.pane.setMaxHeight (Region.USE_PREF_SIZE);
    }


    /**
     * Get the pane which contains the buttons.
     *
     * @return The pane
     */
    public Pane getPane ()
    {
        return this.pane;
    }


    /**
     * Set the minimum size of the buttons.
     *
     * @param width The width
     * @param height The height
     */
    public void setMinimumButtonSize (final double width, final double height)
    {
        this.multiSamplesButton.setMinSize (width, height);
        this.projectsButton.setMinSize (width, height);
    }


    /**
     * Test which of the modes is selected.
     *
     * @return True if projects are selected, false if multi-samples are selected
     */
    public boolean isProjectMode ()
    {
        return this.projectsButton.isSelected ();
    }


    /**
     * Select a mode.
     *
     * @param isProjectMode True to select projects, false to select multi-samples
     */
    public void setProjectMode (final boolean isProjectMode)
    {
        this.toggleGroup.selectToggle (isProjectMode ? this.projectsButton : this.multiSamplesButton);
    }


    /**
     * Add the buttons to the TAB order.
     *
     * @param traversalManager The traversal manager to add them to
     */
    public void addTo (final TraversalManager traversalManager)
    {
        traversalManager.add (this.multiSamplesButton);
        traversalManager.add (this.projectsButton);
    }


    private ToggleButton createButton (final Image icon, final String label, final String tooltip, final String styleClass)
    {
        final ImageView image = new ImageView (icon);
        image.setFitWidth (24);
        image.setPreserveRatio (true);

        final ToggleButton button = new ModeButton (Functions.getText (label), image);
        button.setTooltip (new Tooltip (Functions.getText (tooltip)));
        button.setAlignment (Pos.CENTER_LEFT);
        button.setGraphicTextGap (12);
        button.setMaxWidth (Double.MAX_VALUE);
        button.getStyleClass ().add (styleClass);
        button.setToggleGroup (this.toggleGroup);
        return button;
    }


    /** A toggle button which cannot be de-selected by clicking it again. */
    private static class ModeButton extends ToggleButton
    {
        /**
         * Constructor.
         *
         * @param text The text of the button
         * @param image The icon of the button
         */
        private ModeButton (final String text, final ImageView image)
        {
            super (text, image);
        }


        /** {@inheritDoc} */
        @Override
        public void fire ()
        {
            if (!this.isSelected ())
                super.fire ();
        }
    }
}
