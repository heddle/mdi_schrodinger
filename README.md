# MDI Schrödinger

Solves the one-dimensional Schrödinger equation for wells, barriers, walls and
delta functions, and shows why the energies come out as they do. Built on
[MDI](https://github.com/heddle/mdi).

![Two attractive delta functions with the wavefunction, its slope and averages](docs/two-deltas.png)

![A wave at a resonance between two barriers, with transmission against energy](docs/resonance.png)

![A wave packet partly caught between two barriers](docs/packet.png)

![The energy bands of a comb of delta functions](docs/bands.png)

## Run the prebuilt download

[Download the latest runnable ZIP](https://github.com/heddle/mdi_schrodinger/releases/latest/download/mdi_schrodinger-runnable.zip) · [Release notes](https://github.com/heddle/mdi_schrodinger/releases/latest).

With Java 17 or newer installed, extract the entire ZIP, open a terminal in the
extracted folder, and run:

```bash
java -jar mdi_schrodinger.jar
```

Keep the bundled `lib` folder next to the JAR. No Maven build is required.

Before publication, the release workflow smoke-tests the runnable ZIP on Linux,
Windows, Intel macOS, and Apple Silicon macOS with Java 17, launching it without
Maven.

## Build from source

You need Java 17 or later and Maven.

```bash
mvn compile exec:java
```

## What it does

- **Potentials** are made of steps. Each edge can have a delta function, and
  each end can be an infinite wall. Drag edges and steps with the mouse or type
  numbers.
- **Levels** are drawn on the potential. Click one to see its wavefunction,
  and below it either the slope or |ψ|², on the same x axis. The part of |ψ|² where
  E < V is shaded.
- **Trial energies**: drag the energy line anywhere, and the wavefunction runs
  away on the right unless the energy is a level. Finding the levels this way
  shows why energy is quantized.
- **At an Edge** shows ψ and its slope on both sides of an edge. Both match at a
  step, the slope jumps by (2mα/ħ²)ψ at a delta function, and it may jump at an
  infinite wall, where ψ is zero.
- **Averages** gives the energies ⟨T⟩ and ⟨V⟩, ⟨x⟩, σx, σp and the chance of
  finding the particle in each region, including where E < V.
- **Scattering** sends in a wave from either side and plots how much gets through
  at every energy, on a plain or a logarithmic scale. Raise the energy line above
  the potential on either side and the main view shows that wave: real and
  imaginary parts, with |ψ|² below them if you like. Zoom in to look closely at a resonance.
- **Wave Packet** lets time run. Send a packet at the potential, or mix two
  levels, then play it or drag to any time, back as well as forward. It shows how
  much is on either side, next to what scattering predicts.
- **Smooth potentials** too: a harmonic bowl, a molecule, Gaussian and 1/cosh²
  wells or bumps, a double well, a ramp, and a row of smooth wells.
- **Bands** repeats the potential without end, as in a crystal, and shows its
  energy bands, gaps and effective masses.
- **Labs** has 29 experiments to work through, from a box and tunneling to
  resonances, moving packets, a vibrating molecule, and energy bands.
- Units are eV and nm with any mass, or ħ = m = 1.
- Press the **i** button on a view for a page about it. Right-click a plot to
  save a picture.

## Write a lab

**File > Save Potential** keeps yours as JSON. Add these fields in a text editor:

| Field | Meaning |
| --- | --- |
| `title` | Shown at the top |
| `notes` | What to do |
| `level` | The level to start at, counting from 1 |
| `energy` | An energy to start at instead of a level. Above the potential on either side it is a wave coming in |
| `fromRight` | `true` if that wave comes in from the right |
| `packet` | Opens Wave Packet. Give `center` and `width`, or leave them out to have them chosen. `"mix": true` mixes the level with the next one |
| `shape` | A smooth potential instead of `edges`, `levels` and `deltas`. Give `kind` and `values`, as in labs 23 to 26 |
| `density` | `true` shows \|ψ\|² under the wavefunction instead of its slope |
| `crystal` | Opens Bands. Give `period`, or leave it out to have it chosen |

`edges` go from left to right. `levels` has the potential in each region, so it
is one longer. `deltas` has the strength at each edge, as energy times length.

## How it works

`edu.cnu.mdi.schrodinger.model` has no Swing. In each region the solution is a
sine, an exponential or a straight line, so it is exact, and it is joined at the
edges.

- **No level is missed.** The number of zeros of the solution at any energy is
  the number of levels below it. Each level is found by halving an interval on
  that count, which works even for pairs of levels that are very close.
- **Thick barriers are safe.** The growing and falling parts of the solution are
  followed separately, and a state is built from both ends and joined where that
  is most accurate. In a symmetric potential the states are exactly even or odd.
- **Kinetic energy** comes from the square of the slope, which is right at walls
  and delta functions too, where the curvature is infinite.
- **Narrow resonances are found.** Each one adds a zero to the solution inside the
  potential, so counting zeros finds it even if it is far narrower than a pixel.
  The transmission curve then gets more points wherever it is steep.
- **Tunneling stays accurate.** A scattering wave is followed from the side it
  leaves by, back to where it comes from, which is the way it grows in a barrier.
- **Time is exact too.** A moving wave is a sum of exact states, each turning at its
  own rate, so there are no time steps. If the particle can escape, walls are put
  too far away for an echo to come back while you watch.
- **Smooth potentials** are made of about 400 thin steps, with heights chosen so that
  the error in an energy falls with the fourth power of their width. Everything
  above then works for them as it is.
- **Bands** come from carrying a solution exactly across one copy. With walls around
  it there is one level in every gap, so no band is missed.

At most 40 edges are allowed, and the first 30 levels are found.

## Test

```bash
mvn verify
```

The solver is checked against textbook results and, for random potentials,
against a separate grid method. Transmission is checked in the same two ways, and
T + R = 1 without being assumed. Moving packets are checked against the formula
for a free one, a separate grid method, and the transmission. Smooth
potentials are checked against the exact answers for a bowl, a molecule, a ramp and
1/cosh², and bands against the formula for a row of deltas and the Mathieu equation.
Each lab is checked to do what its notes say.

The desktop check needs a display. It uses mouse events and saves screenshots
in `target/`:

```bash
mvn test-compile exec:java -Dexec.mainClass=edu.cnu.mdi.schrodinger.view.DesktopSmoke -Dexec.classpathScope=test
```

## Release

Set the version in `pom.xml`, date the entry in `CHANGELOG.md`, and push a tag
such as `v0.1.1`. The **Publish release** workflow builds the ZIP, checks it on all
four desktops and then publishes it. Run the workflow by hand without a tag to
rehearse. To build and check the ZIP on your own computer:

```bash
bash scripts/build-runnable.sh
```

```bash
bash scripts/smoke-test-zip.sh target/mdi_schrodinger-0.1.1-runnable.zip
```

The check in `scripts/ReleaseDesktopSmoke.java` counts 29 labs and uses labs 3, 17
and 27, so update it when labs are added or changed.

## License

[MIT](LICENSE). Copyright 2026 David Heddle. The ZIP includes the licenses of the
libraries it bundles. Those that the libraries do not carry themselves are in
`docs/runtime-licenses`, so update them when dependencies change.
