use strict; use warnings;
my @w; while(<>){chomp; my @f=split /\t/,$_,-1; next unless $f[0] eq 'threat' && $f[10]; my ($st)=$f[8]=~/\$threatinc_strata=([\d.]+)/; my ($x,$y)=split /,/,$f[10]; push @w,{sys=>$f[1],name=>$f[2],size=>$f[4],st=>$st//0,x=>$x,y=>$y}}
my $tot=0; $tot+=$_->{st} for @w; printf "%d hives, %.0f strata\n", scalar @w, $tot;
for my $range (20, 0) {
  my %bucket; my @rows;
  for my $a (@w) { my $d=0; my $near=1e9;
    for my $b (@w) { next if $a==$b; my $ly=sqrt(($a->{x}-$b->{x})**2+($a->{y}-$b->{y})**2)/2000; $near=$ly if $ly>0 && $ly<$near; next if $range && $ly>$range; $d+=$b->{st}/(1+($ly/10)**2) }
    my $raw = $d>0 ? 0.10*log($d/6400)/log(2) : -0.3; my $acc = $raw>0.5?0.5:($raw<-0.3?-0.3:$raw); my $ship=int(($acc+0.5)/0.1+1e-4);
    $bucket{$ship}++; push @rows,[$raw,$d,$a,$near];
  }
  printf "range %s ly: shipping units -> worlds: %s\n", $range||'none', join ' ', map {"$_:x$bucket{$_}"} sort {$a<=>$b} keys %bucket;
  @rows = sort {$a->[0]<=>$b->[0]} @rows;
  printf "   lowest: %-22s %-20s sz%d density %8.0f raw %+.0f%% (nearest other system %.1f ly)\n", $_->[2]{sys},$_->[2]{name},$_->[2]{size},$_->[1],100*$_->[0],$_->[3] for @rows[0..7];
  my @m = map {$_->[0]} @rows; printf "   median raw %+.0f%%, max raw %+.0f%%; worlds above the +50%% cap: %d\n", 100*$m[@m/2], 100*$m[-1], scalar(grep {$_>0.5} @m);
}
