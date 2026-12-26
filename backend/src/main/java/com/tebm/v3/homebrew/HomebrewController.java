package com.tebm.v3.homebrew;

import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.homebrew.HomebrewDtos.AttackRequest;
import com.tebm.v3.homebrew.HomebrewDtos.HomebrewResponse;
import com.tebm.v3.homebrew.HomebrewDtos.PowerRequest;
import com.tebm.v3.homebrew.HomebrewDtos.SpellRequest;
import com.tebm.v3.homebrew.HomebrewDtos.WeaponRequest;
import com.tebm.v3.item.Item;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** A forja da campanha: armas, magias, itens, raças, classes e tudo mais criado pelo Mestre. */
@RestController
@RequestMapping("/api/v1/campaigns/{campaignId}/homebrew")
public class HomebrewController {

    private final Arsenal arsenal;

    HomebrewController(Arsenal arsenal) {
        this.arsenal = arsenal;
    }

    @GetMapping
    public HomebrewResponse list(@PathVariable UUID campaignId) {
        return arsenal.list(campaignId);
    }

    @PostMapping("/weapons")
    @ResponseStatus(HttpStatus.CREATED)
    public Weapon createWeapon(@PathVariable UUID campaignId, @Valid @RequestBody WeaponRequest request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/weapons/{id}")
    public Weapon editWeapon(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody WeaponRequest request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/spells")
    @ResponseStatus(HttpStatus.CREATED)
    public Spell createSpell(@PathVariable UUID campaignId, @Valid @RequestBody SpellRequest request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/spells/{id}")
    public Spell editSpell(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody SpellRequest request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/attacks")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomAttack createAttack(@PathVariable UUID campaignId, @Valid @RequestBody AttackRequest request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/attacks/{id}")
    public CustomAttack editAttack(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody AttackRequest request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/powers")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomPower createPower(@PathVariable UUID campaignId, @Valid @RequestBody PowerRequest request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/powers/{id}")
    public CustomPower editPower(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody PowerRequest request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public Item createItem(@PathVariable UUID campaignId, @Valid @RequestBody Item request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/items/{id}")
    public Item editItem(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody Item request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/races")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomRace createRace(@PathVariable UUID campaignId, @Valid @RequestBody CustomRace request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/races/{id}")
    public CustomRace editRace(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody CustomRace request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/classes")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomClass createClass(@PathVariable UUID campaignId, @Valid @RequestBody CustomClass request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/classes/{id}")
    public CustomClass editClass(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody CustomClass request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/subclasses")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomSubclass createSubclass(@PathVariable UUID campaignId, @Valid @RequestBody CustomSubclass request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/subclasses/{id}")
    public CustomSubclass editSubclass(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody CustomSubclass request) {
        return arsenal.save(campaignId, id, request);
    }

    @PostMapping("/backgrounds")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomBackground createBackground(@PathVariable UUID campaignId, @Valid @RequestBody CustomBackground request) {
        return arsenal.save(campaignId, null, request);
    }

    @PutMapping("/backgrounds/{id}")
    public CustomBackground editBackground(@PathVariable UUID campaignId, @PathVariable UUID id, @Valid @RequestBody CustomBackground request) {
        return arsenal.save(campaignId, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID campaignId, @PathVariable UUID id) {
        arsenal.delete(campaignId, id);
    }
}
