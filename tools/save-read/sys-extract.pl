use strict; use warnings;
open my $h, "<:raw", $ARGV[0] or die $!;
my (@stack, %vec, $afterHP, @out);
while (my $l = <$h>) {
  if ($l =~ /^<\w+ z="(\d+)">(-?[\d.E-]+)\|(-?[\d.E-]+)</) { $vec{$1} = [$2, $3]; }
  if ($l =~ /cl="Sstm" z="(\d+)" dN="([^"]*)"/ || $l =~ /^<Sstm z="(\d+)" dN="([^"]*)"/) { my $n = $2; $n =~ s/ Star System$//; push @stack, $n; }
  if ($afterHP) {
    $afterHP = 0;
    my $v;
    if ($l =~ /^<l z="\d+">(-?[\d.E-]+)\|(-?[\d.E-]+)<\/l>/) { $v = [$1, $2]; }
    elsif ($l =~ /^<l ref="(\d+)"/) { $v = $vec{$1}; }
    if ($v || $l =~ /^<l[ >]/) { my $n = pop @stack; push @out, [$n, $v] if defined $n; }
  }
  $afterHP = 1 if $l =~ /^<\/hP>/;
}
for my $o (@out) { print join("\t", $o->[0], $o->[1] ? sprintf("%.0f", $o->[1][0]) : "?", $o->[1] ? sprintf("%.0f", $o->[1][1]) : "?"), "\n"; }
print STDERR "unclosed: @stack\n" if @stack;
