// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.format.directwave;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;


/**
 * A DirectWave bank (DWB file). It starts with the same header as a program file (but with the
 * magic 'DwBk') and contains a bank settings block, 16 channel blocks (one per MIDI channel) and
 * 128 program blocks. The payload of a program block is identical to the content of a DWP file
 * starting at offset 0x30. A program is therefore read by putting the header of a program file and
 * the header of its program block in front of the payload, which results in the same bytes as the
 * DWP file of that program (see DIRECTWAVE_DWP_FORMAT.md in the design documentation).
 *
 * @author Jürgen Moßgraber
 */
public class DirectWaveBank
{
    /** The number of program slots of a bank. */
    public static final int NUMBER_OF_PROGRAMS = 128;


    /**
     * The settings of one MIDI channel of the bank.
     *
     * @param midiChannel The MIDI channel (0-15)
     * @param program The index of the program slot which the channel plays (0-127)
     * @param volume The volume of the channel in the range of [0..1]
     * @param panning The panning of the channel in the range of [0..1], 0.5 is center
     * @param expression The expression of the channel in the range of [0..1]
     * @param pitchBendRange The pitch-bend range of the channel in cents, negative values invert
     *            the direction
     * @param isMuted True if the channel is muted
     * @param isSoloed True if the channel is soloed
     */
    public record Channel (int midiChannel, int program, double volume, double panning, double expression, int pitchBendRange, boolean isMuted, boolean isSoloed)
    {
        // Intentionally empty
    }


    private final byte []               header;
    private final int                   version;
    private final List<Channel>         channels = new ArrayList<> ();
    private final List<DirectWaveChunk> programs = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param header The header of the file
     */
    private DirectWaveBank (final byte [] header)
    {
        this.header = header;
        this.version = header[DirectWaveTag.PREAMBLE_VERSION_OFFSET] & 0xFF;
    }


    /**
     * Parse the content of a DWB file.
     *
     * @param content The content of the file
     * @return The bank or empty if the content is not a valid bank
     */
    public static Optional<DirectWaveBank> parse (final byte [] content)
    {
        if (content.length < DirectWaveTag.HEADER_SIZE)
            return Optional.empty ();
        final Optional<List<DirectWaveChunk>> chunks = DirectWaveChunk.parseAll (content, DirectWaveTag.HEADER_SIZE);
        if (chunks.isEmpty ())
            return Optional.empty ();

        final byte [] header = new byte [DirectWaveTag.HEADER_SIZE];
        System.arraycopy (content, 0, header, 0, header.length);
        final DirectWaveBank bank = new DirectWaveBank (header);

        for (final DirectWaveChunk chunk: chunks.get ())
            switch (chunk.getTag ())
            {
                case DirectWaveTag.TAG_PROGRAM:
                    bank.programs.add (chunk);
                    break;

                case DirectWaveTag.TAG_BANK_CHANNEL:
                    final byte [] payload = chunk.getPayload ();
                    if (payload.length >= DirectWaveTag.CHANNEL_EXPRESS_OFFSET + 4)
                    {
                        final int midiChannel = payload[0] & 0x0F;
                        final int program = DirectWaveChunk.readIntLE (payload, DirectWaveTag.CHANNEL_PROGRAM_OFFSET);
                        final double volume = DirectWaveChunk.readFloatLE (payload, DirectWaveTag.CHANNEL_VOLUME_OFFSET);
                        final double panning = DirectWaveChunk.readFloatLE (payload, DirectWaveTag.CHANNEL_PANNING_OFFSET);
                        final double expression = DirectWaveChunk.readFloatLE (payload, DirectWaveTag.CHANNEL_EXPRESS_OFFSET);
                        final int pitchBendRange = DirectWaveChunk.readIntLE (payload, DirectWaveTag.CHANNEL_PB_RANGE_OFFSET);
                        final boolean isMuted = payload[DirectWaveTag.CHANNEL_MUTE_OFFSET] != 0;
                        final boolean isSoloed = payload[DirectWaveTag.CHANNEL_SOLO_OFFSET] != 0;
                        bank.channels.add (new Channel (midiChannel, program, volume, panning, expression, pitchBendRange, isMuted, isSoloed));
                    }
                    break;

                default:
                    // The bank settings block is not used
                    break;
            }

        return bank.programs.isEmpty () ? Optional.empty () : Optional.of (bank);
    }


    /**
     * Get the format version of the bank (the byte at offset 4).
     *
     * @return The version
     */
    public int getVersion ()
    {
        return this.version;
    }


    /**
     * Get the settings of the MIDI channels.
     *
     * @return The channels in the order of the file
     */
    public List<Channel> getChannels ()
    {
        return Collections.unmodifiableList (this.channels);
    }


    /**
     * Get the pitch-bend range of the first channel which plays a program slot.
     *
     * @param slot The index of the program slot (0-127)
     * @return The pitch-bend range in cents or empty if no channel plays the slot
     */
    public Optional<Integer> getPitchBendRange (final int slot)
    {
        for (final Channel channel: this.channels)
            if (channel.program () == slot)
                return Optional.of (Integer.valueOf (channel.pitchBendRange ()));
        return Optional.empty ();
    }


    /**
     * Get the top level chunks of a program.
     *
     * @param slot The index of the program slot (0-127)
     * @return The chunks or empty if the slot does not exist or does not contain a valid program
     */
    public Optional<List<DirectWaveChunk>> getProgramChunks (final int slot)
    {
        if (slot < 0 || slot >= this.programs.size ())
            return Optional.empty ();

        final byte [] payload = this.programs.get (slot).getPayload ();
        final byte [] content = new byte [DirectWaveTag.HEADER_SIZE + 12 + payload.length];
        System.arraycopy (this.header, 0, content, 0, DirectWaveTag.HEADER_SIZE);
        System.arraycopy (DirectWaveTag.MAGIC, 0, content, 0, DirectWaveTag.MAGIC.length);
        DirectWaveChunk.writeIntLE (content, DirectWaveTag.HEADER_SIZE, DirectWaveTag.TAG_PROGRAM);
        DirectWaveChunk.writeIntLE (content, DirectWaveTag.HEADER_SIZE + 4, payload.length);
        System.arraycopy (payload, 0, content, DirectWaveTag.HEADER_SIZE + 12, payload.length);
        return DirectWaveDetector.parseBlockStream (content);
    }
}
