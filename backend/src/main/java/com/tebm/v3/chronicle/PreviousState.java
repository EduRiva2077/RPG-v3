package com.tebm.v3.chronicle;

import com.tebm.v3.scene.Prop;
import com.tebm.v3.token.TokenState;

import java.util.List;
import java.util.UUID;

/** cells só existe quando a ação mexeu no cenário. */
record PreviousState(int round, UUID activeTokenId, List<TokenState> tokens, Cells cells) {

    record Cells(boolean fogEnabled, String revealed, String difficult, String walls, List<Prop> props) {
    }
}
