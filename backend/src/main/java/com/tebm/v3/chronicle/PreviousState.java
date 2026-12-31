package com.tebm.v3.chronicle;

import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.puzzle.Puzzle;
import com.tebm.v3.scene.Prop;
import com.tebm.v3.token.TokenState;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** cells só existe quando a ação mexeu no cenário; puzzles, carried e initiatives, quando mexeu neles. */
record PreviousState(int round, UUID activeTokenId, List<TokenState> tokens, Cells cells, List<Puzzle> puzzles, Carried carried,
                     Map<UUID, Integer> initiatives) {

    /** used é o item gasto; inventory, a mochila inteira, só existe em linhas antigas da Crônica. */
    record Carried(UUID characterId, List<InventoryEntry> inventory, InventoryEntry used) {
    }

    record Cells(boolean fogEnabled, String revealed, String difficult, String walls, List<Prop> props) {
    }
}
