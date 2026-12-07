package ma.sanaa.pulseops.platform;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chaos")
public class ChaosController {

    private final ChaosState state;

    public ChaosController(ChaosState state) {
        this.state = state;
    }

    @GetMapping
    public ChaosSettings current() {
        return state.get();
    }

    @PutMapping
    public ChaosSettings update(@RequestBody ChaosSettings settings) {
        return state.update(settings);
    }
}
