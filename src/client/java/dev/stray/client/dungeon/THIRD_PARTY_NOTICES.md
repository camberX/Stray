# Third-party code in the leap menu

`DungeonParty` and `LeapMenu` are ported from [NoammAddons](https://github.com/Noamm9/NoammAddons)
by Noamm9 (its `DungeonListener` and `LeapMenu`), which is dedicated to the public domain under
[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). The leap logic (reading the heads,
sorting, the slot click and the close afterwards) is kept as in the original; the menu's look and
the teammate POV are Stray's own.

The leap menu's Custom order follows "Custom sorting" (`/od leaporder`) in
[Odin](https://github.com/odtheking/Odin) by odtheking, under the BSD 3-Clause licence. Its licence
text ships in the jar at `licenses/odin/LICENSE.txt`.

`MaskTimers` is ported from NoammAddons' `MaskTimers` (same author and licence), as it was before
commit `45679592` hid masks off cooldown in every style. Only the Zyryon style is kept.

The M4 (Thorn) features in `m4/` are ported from [BirdAddon](https://github.com/BarefootBird/BirdAddon)
by BarefootBird, an Odin addon, under the BSD 3-Clause licence. Its licence text ships in the jar at
`licenses/birdaddon/LICENSE.txt`:

    Copyright (c) 2025
    All rights reserved.

    Redistribution and use in source and binary forms, with or without modification, are permitted
    provided that the following conditions are met:
        * Redistributions of source code must retain the above copyright notice, this list of
          conditions and the following disclaimer.
        * Redistributions in binary form must reproduce the above copyright notice, this list of
          conditions and the following disclaimer in the documentation and/or other materials
          provided with the distribution.
        * Neither the name of the $ORGANIZATION nor the names of its contributors may be used to
          endorse or promote products derived from this software without specific prior written
          permission.

    THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR
    IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND
    FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL $COPYRIGHT_HOLDER BE LIABLE FOR
    ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
    LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR
    BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT
    LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
    SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

`item/AutoHotbar` and `ui/AutoHotbarScreen` are ported from NoammAddons' `AutoHotbar` and
`AutoHotbarScreen` (same author and CC0 licence), from before they were removed upstream in April 2026.

`dungeon/autoleap/` (AutoLeap, LeapRunner, F7Phase) and `mixin/LeapSilentMixin` are ported from quoi's
`module/impl/floor7/autoleap` (https://github.com/jcnlk/quoi, GPL-3.0) by jcnlk, used with his permission.
