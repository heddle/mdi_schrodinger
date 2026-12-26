# MDI Schrödinger

Solves the one-dimensional Schrödinger equation for wells, barriers, walls and
delta functions, and shows why the energies come out as they do. Built on
[MDI](https://github.com/heddle/mdi).

![Two attractive delta functions with the wavefunction, its slope and averages](docs/two-deltas.png)

## Run it

You need Java 17 or later and Maven.

```bash
mvn compile exec:java
```

## What it does

- **Potentials** are constant in pieces. Each edge can have a delta function, and
  each end can be an infinite wall. Drag edges and steps with the mouse or type
  numbers.
- **Levels** are drawn on the potential. Click one to see its wavefunction and
  the slope below it, on the same x axis.
- **Trial energies**: drag the energy line anywhere, and the wavefunction runs
  away on the right unless the energy is a level. Finding the levels this way
  shows why energy is quantized.
- **At an Edge** shows ψ and its slope on both sides of an edge. Both match at a
  step, the slope jumps by (2mα/ħ²)ψ at a delta function, and it may jump at an
  infinite wall, where ψ is zero.
- **Averages** gives the energies ⟨T⟩ and ⟨V⟩, ⟨x⟩, σx, σp and the chance of
  finding the particle in each region, including where E < V.
- **Labs** has ten experiments to work through, from a box to energy bands.
- Units are eV and nm with any mass, or ħ = m = 1.
- Press the **i** button on a view for a page about it. Right-click a plot to
  save a picture.

States that are not bound, transmission through barriers, and moving wave
packets are not there yet.

## Write a lab

**File > Save Potential** keeps yours as JSON. Add these fields in a text editor:

| Field | Meaning |
| --- | --- |
| `title` | Shown at the top |
| `notes` | What to do |
| `level` | The level to start at, counting from 1 |
| `energy` | A trial energy to start at instead of a level |

`edges` go from left to right. `levels` has the potential in each region, so it
is one longer. `deltas` has the strength at each edge, as energy times length.

## How it works

`edu.cnu.mdi.schrodinger.model` has no Swing. In each region the solution is a
sine, an exponential or a straight line, so it is exact, and it is joined at the
edges. Nothing is put on a grid.

- **No level is missed.** The number of zeros of the solution at any energy is
  the number of levels below it. Each level is found by halving an interval on
  that count, which works even for pairs of levels that are very close.
- **Thick barriers are safe.** The growing and falling parts of the solution are
  followed separately, and a state is built from both ends and joined where that
  is most accurate. In a symmetric potential the states are exactly even or odd.
- **Kinetic energy** comes from the square of the slope, which is right at walls
  and delta functions too, where the curvature is infinite.

At most 40 edges are allowed, and the first 30 levels are found.

## Test

```bash
mvn verify
```

The solver is checked against textbook results and, for random potentials,
against a separate grid method. Each lab is checked to do what its notes say.

The desktop check needs a display. It uses mouse events and saves screenshots
in `target/`:

```bash
mvn test-compile exec:java -Dexec.mainClass=edu.cnu.mdi.schrodinger.view.DesktopSmoke -Dexec.classpathScope=test
```

## License

[MIT](LICENSE). Copyright 2026 David Heddle.
