use strict; use warnings;
my ($save, $acc) = @ARGV;
my %accOf; if (open my $a, "<", $acc) { while (<$a>) { chomp; s/\r//; my ($p, $sh, $n) = split /\|/; $accOf{$n} = $p; } close $a; }
open my $h, "<:raw", $save or die $!;
my (%sysName, @m, $cur, $lastCL, $lastCLline, $want);
while (my $l = <$h>) {
  if ($l =~ /cl="Sstm" z="(\d+)" dN="([^"]*)"/ || $l =~ /^<Sstm z="(\d+)" dN="([^"]*)"/) { $sysName{$1} = $2; }
  if ($l =~ /^<cL cl="Sstm" (?:ref|z)="(\d+)"/) { $lastCL = $1; $lastCLline = $.; }
  if ($l =~ /^<(?:market|m|gatheringPoint) cl="Market" z="(\d+)"/ || $l =~ /^<Market z="(\d+)"/) {
    $cur = { z => $1, sys => (defined $lastCL && $. - $lastCLline < 60 ? $lastCL : undef) }; push @m, $cur; $want = 'name'; next;
  }
  next unless $cur;
  if ($want eq 'name' && $l =~ /^<name>([^<]*)</) { $cur->{name} = $1; $want = 'size'; next; }
  if (!defined $cur->{loc} && $l =~ /^<size>(\d+)<\/size>/) { $cur->{sizeTry} = $1; $cur->{sizeLine} = $.; next; }
  if (!defined $cur->{loc} && $l =~ /^<location z="\d+">(-?[\d.E-]+)\|(-?[\d.E-]+)</ && defined $cur->{sizeLine} && $. == $cur->{sizeLine} + 1) {
    $cur->{loc} = [$1, $2]; $cur->{size} = $cur->{sizeTry}; next; }
  if (defined $cur->{loc} && !defined $cur->{fac} && $l =~ /^<factionId>([^<]*)</) { $cur->{fac} = $1; next; }
  if (defined $cur->{fac} && !defined $cur->{strata} && $l =~ /^<st>\$threatinc_strata<\/st>/) { my $n = <$h>; $cur->{strata} = $1 if $n =~ /<fp>([\d.E-]+)</; next; }
}
close $h;
my ($n, $nt) = (0, 0);
for my $x (@m) { next unless $x->{loc}; $n++;
  my $s = defined $x->{sys} && $sysName{$x->{sys}} ? $sysName{$x->{sys}} : "";
  $s =~ s/ Star System$//;
  my $a = exists $accOf{$x->{name} // ""} ? $accOf{$x->{name}} : "";
  $nt++ if ($x->{fac} // "") eq "threat";
  print join("\t", $x->{fac} // "?", $x->{name} // "?", $x->{size}, sprintf("%.0f", $x->{loc}[0]), sprintf("%.0f", $x->{loc}[1]), defined $x->{strata} ? sprintf("%.0f", $x->{strata}) : "", $s, $a), "\n"; }
print STDERR "markets $n, threat $nt\n";
