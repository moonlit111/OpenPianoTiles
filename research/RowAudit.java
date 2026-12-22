import java.nio.file.*;
import java.util.*;
import org.openpianotiles.core.*;

/** Pass the assets directory and optionally --grid to compare with the 0.2.4 layout. */
class RowAudit {
    public static void main(String[] args) throws Exception {
        Path assets = Path.of(args[0]);
        boolean grid = args.length > 1 && args[1].equals("--grid");
        var tempos = new HashMap<String,List<Pulse>>();
        for (String line : Files.readAllLines(assets.resolve("echoes/beats.tsv"))) {
            var fields = line.split("\t");
            var list = new ArrayList<Pulse>();
            for (int i=2;i<fields.length;i++) {
                var a = fields[i].split(",");
                list.add(new Pulse(Integer.parseInt(a[0]), Double.parseDouble(a[1]),
                                   Integer.parseInt(a[2]), Double.parseDouble(a[3])));
            }
            tempos.put(fields[0]+".mid",list);
        }
        int count=0, keys=0, pairs=0, gaps=0, sustained=0, large=0, longGaps=0, wideSustained=0, tiny=0;
        int holds=0, notes=0, maxShift=0;
        long shift=0;
        for (var dir : List.of("songs","echoes")) {
            try (var files=Files.newDirectoryStream(assets.resolve(dir),"*.mid")) {
                for (Path f:files) {
                    var name=f.getFileName().toString();
                    var pulses=tempos.get(name);
                    var data=Files.readAllBytes(f);
                    var c=ChartKt.makeChart(data,true,pulses,Difficulty.STANDARD,grid);
                    var tiles=c.getTiles();
                    var original=grid ? ChartKt.makeChart(data,true,pulses,Difficulty.STANDARD,false) : c;
                    int group=0, note=0;
                    for (var t:tiles) {
                        if (t.isLong()) holds++;
                        for (var tone:t.getTones()) {
                            var source=original.getTiles().get(group);
                            var ref=source.getTones().get(note++);
                            int diff=Math.abs(t.getTime()+tone.getOffset()-source.getTime()-ref.getOffset());
                            if (tone.getPitch()!=ref.getPitch() || tone.getVelocity()!=ref.getVelocity() ||
                                    tone.getDuration()!=ref.getDuration() || diff>38) throw new AssertionError(name);
                            maxShift=Math.max(maxShift,diff);
                            shift+=diff;
                            notes++;
                            if (note==source.getTones().size()) { group++; note=0; }
                        }
                    }
                    if (group!=original.getTiles().size() || note!=0) throw new AssertionError(name);
                    count++;
                    keys+=tiles.size();
                    if (name.startsWith("e9187d")) explain(data,c,pulses,grid);
                    for (int i=0;i<tiles.size()-1;i++) {
                        var t=tiles.get(i);
                        int next=tiles.get(i+1).getTime(), space=next-t.getEndTime();
                        if (space<0) throw new AssertionError(name);
                        pairs++;
                        if (space==0) continue;
                        gaps++;
                        if (space<=20) tiny++;
                        if (t.isLong()) longGaps++;
                        if (space>=c.getRowMs()) large++;
                        if (t.getTime()+t.getSoundEnd()>=next) {
                            sustained++;
                            if (space>=c.getRowMs()) wideSustained++;
                        }
                    }
                }
            }
        }
        System.out.printf("files=%d keys=%d pairs=%d gaps=%d upTo20ms=%d afterHold=%d sustainToNext=%d wide=%d wideSustained=%d%n",
                count,keys,pairs,gaps,tiny,longGaps,sustained,large,wideSustained);
        System.out.printf("grid=%b holds=%d notes=%d meanAbsShift=%.2f ms maxAbsShift=%d ms%n",
                grid,holds,notes,(double)shift/notes,maxShift);
    }

    private static void explain(byte[] data,Chart chart,List<Pulse> pulses,boolean grid) {
        var music=new Midi(data).read();
        // This transcription has a single effective tempo throughout.
        if (music.getTempos().stream().anyMatch(t -> t.getMicros()!=500000)) throw new AssertionError();
        int[] at=music.getNotes().stream().mapToInt(n -> (int)Math.round(n.getTick()*500.0/music.getPpq())).toArray();
        var starts=new ArrayList<Integer>();
        int n=0;
        for (var t:chart.getTiles()) {
            starts.add(n);
            if (!grid && at[n]-at[0]!=t.getTime()) throw new AssertionError();
            n+=t.getTones().size();
        }
        starts.add(n);
        var rhythm=Rhythm.Companion.estimate(at,music,pulses).fit(starts,at);
        var boundaries=rhythm.boundaries(starts,at);
        var tiles=chart.getTiles();
        System.out.printf("e9187d reference=%.5f ms fixed=%.0f ms%n",rhythm.getRowMs(),chart.getRowMs());
        for (int i=0;i<tiles.size()-1;i++) {
            var t=tiles.get(i);
            int next=tiles.get(i+1).getTime();
            if (i<10 || (!grid && next-t.getTime()==chart.getRowMs())) {
                System.out.printf("#%d start=%d interval=%d refRows=%.5f drawn=%d gap=%d soundEndRelative=%d hold=%b%n",
                    i+1,t.getTime(),next-t.getTime(),boundaries[i+1]-boundaries[i],
                    t.getEndTime()-t.getTime(),next-t.getEndTime(),t.getSoundEnd(),t.isLong());
            }
        }
    }
}
