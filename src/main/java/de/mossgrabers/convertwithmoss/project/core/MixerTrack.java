// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.project.core;

import java.util.Arrays;
import java.util.List;

import com.bitwig.dawproject.Channel;
import com.bitwig.dawproject.ContentType;
import com.bitwig.dawproject.Lane;
import com.bitwig.dawproject.MixerRole;
import com.bitwig.dawproject.RealParameter;
import com.bitwig.dawproject.Track;
import com.bitwig.dawproject.Unit;


/**
 * A track with its mixer settings including the ones of its parent groups. Used by formats which do
 * not support groups.
 *
 * @param track The track
 * @param channel The channel of the track, null if there is none
 * @param name The name of the track
 * @param volume The volume
 * @param panorama The panorama
 * @param isMuted True if the track is muted
 * @param isSoloed True if the track is soloed
 *
 * @author Jürgen Moßgraber
 */
public record MixerTrack (Track track, Channel channel, String name, double volume, double panorama, boolean isMuted, boolean isSoloed)
{
    /**
     * Collect all tracks which can contain clips. The volume and mute state of the groups is
     * applied to their tracks.
     *
     * @param lanes The tracks and channels
     * @param groupVolume The volume of the parent groups
     * @param isGroupMuted True if one of the parent groups is muted
     * @param tracks Where to add the tracks
     * @return The channel of the master track, null if there is none
     */
    public static Channel collect (final List<? extends Lane> lanes, final double groupVolume, final boolean isGroupMuted, final List<MixerTrack> tracks)
    {
        Channel master = null;
        if (lanes == null)
            return master;
        for (final Lane lane: lanes)
        {
            if (lane instanceof final Channel channel && channel.role == MixerRole.MASTER)
                master = channel;
            if (!(lane instanceof final Track track))
                continue;

            final Channel channel = track.channel;
            final boolean isGroup = !track.tracks.isEmpty ();
            // Bitwig exports groups with the role master as well
            if (channel != null && channel.role == MixerRole.MASTER && !isGroup)
            {
                // The track inside of a group which represents the group is handled with the group
                if (groupVolume == 1 && !isGroupMuted && !isEmptyGroup (track))
                    master = channel;
                continue;
            }

            final Channel groupChannel = channel == null && isGroup ? findGroupChannel (track) : channel;
            final double volume = groupVolume * getVolume (groupChannel);
            final boolean isMuted = isGroupMuted || groupChannel != null && groupChannel.mute != null && groupChannel.mute.value != null && groupChannel.mute.value.booleanValue ();
            final String name = track.name == null || track.name.isBlank () ? "Track " + (tracks.size () + 1) : track.name;
            final boolean isSoloed = groupChannel != null && groupChannel.solo != null && groupChannel.solo.booleanValue ();
            tracks.add (new MixerTrack (track, groupChannel, name, volume, getPanorama (groupChannel), isMuted, isSoloed));

            if (isGroup)
                collect (track.tracks, volume, isMuted, tracks);
        }
        return master;
    }


    /**
     * Check if a track without child tracks is a group.
     *
     * @param track The track
     * @return True if it can only contain tracks
     */
    private static boolean isEmptyGroup (final Track track)
    {
        return track.contentType != null && Arrays.asList (track.contentType).contains (ContentType.TRACKS);
    }


    /**
     * Get the volume of a channel.
     *
     * @param channel The channel, might be null
     * @return The volume factor
     */
    public static double getVolume (final Channel channel)
    {
        final RealParameter volume = channel == null ? null : channel.volume;
        if (volume == null || volume.value == null)
            return 1;
        return volume.unit == Unit.DECIBEL ? Math.pow (10, volume.value.doubleValue () / 20.0) : volume.value.doubleValue ();
    }


    /**
     * Get the panorama of a channel.
     *
     * @param channel The channel, might be null
     * @return The panorama in the range of [-1..1]
     */
    private static double getPanorama (final Channel channel)
    {
        final RealParameter pan = channel == null ? null : channel.pan;
        if (pan == null || pan.value == null)
            return 0;
        final double value = pan.value.doubleValue ();
        return Math.clamp (pan.unit == null || pan.unit == Unit.NORMALIZED ? value * 2.0 - 1.0 : value, -1, 1);
    }


    /**
     * In projects which are created from Reaper projects the mixer settings of a group are stored
     * in a track inside of the group.
     *
     * @param group The group
     * @return The channel, null if there is none
     */
    private static Channel findGroupChannel (final Track group)
    {
        for (final Track track: group.tracks)
            if (track.channel != null && track.channel.role == MixerRole.MASTER)
                return track.channel;
        return null;
    }
}
