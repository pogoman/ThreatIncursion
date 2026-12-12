use strict; use warnings;
my @w; while(<>){chomp; my @f=split /\t/,$_,-1; next unless $f[0] eq 'threat' && $f[10];
  my ($st)=$f[8]=~/\$threatinc_strata=([\d.]+)/; my ($x,$y)=split /,/,$f[10]; my $d=$f[7]=~/\S/?1:0;
  push @w,{id=>scalar(@w),sys=>$f[1],name=>$f[2],size=>$f[4],st=>$st//0,x=>$x/2000,y=>$y/2000,
    metals=>($f[5]=~/refining/&&!$d)?1:0, fuel=>($f[5]=~/fuelprod/&&!$d)?1:0}}
my $N=@w; my @D; for my $a (@w){for my $b (@w){$D[$a->{id}][$b->{id}]=sqrt(($a->{x}-$b->{x})**2+($a->{y}-$b->{y})**2)}}
# returns hashref: world id -> units short, for one input
sub feed { my ($kind,$K,$R,$dead)=@_; my %have; my %slots;
  my @prod = grep {$_->{$kind} && !$dead->{$_->{id}}} @w;
  for my $p (@prod){ $slots{$p->{id}}=$K-1; $have{$p->{id}}=$p->{size} }   # itself first
  my @imp = grep {!exists $have{$_->{id}} && dem($_,$kind)>0} @w;
  my @pairs; for my $i (@imp){ for my $p (@prod){ my $d=$D[$i->{id}][$p->{id}]; push @pairs,[$d,$i,$p] if $d<=$R } }
  # full feeds first (producer at least the importer's demand), nearest first; then partial
  for my $pass (0,1){ for my $pr (sort {$a->[0]<=>$b->[0]} @pairs){ my (undef,$i,$p)=@$pr;
      next if exists $have{$i->{id}} || $slots{$p->{id}}<=0; my $need=dem($i,$kind);
      next if $pass==0 && $p->{size}<$need; $have{$i->{id}}=$p->{size}<$need?$p->{size}:$need; $slots{$p->{id}}-- } }
  my %short; for my $x (@w){ my $n=dem($x,$kind); my $h=$have{$x->{id}}//0; $h=$n if $h>$n; $short{$x->{id}}=$n-$h }
  my $spare=0; $spare+=$_ for values %slots; return (\%short,$spare) }
sub dem { my ($x,$kind)=@_; $kind eq 'metals' ? $x->{size} : ($x->{size}>2?$x->{size}-2:0) }
sub state { my ($K,$R,$dead)=@_; my ($m,$ms)=feed('metals',$K,$R,$dead); my ($f,$fs)=feed('fuel',$K,$R,$dead);
  my ($hold,$starve,$mass)=(0,0,0); my %st; for my $x (@w){ my $s=$m->{$x->{id}}+$f->{$x->{id}};
    my $fam = ($x->{size}>=2 && $m->{$x->{id}}>=$x->{size}) || ($x->{size}>=4 && $f->{$x->{id}}>=$x->{size}-2);
    if($s>=2||$fam){$starve++;$mass+=$x->{st};$st{$x->{id}}=1}elsif($s==1){$hold++} }
  return ($starve,$hold,$mass,$ms,$fs,\%st) }

my $tot=0; $tot+=$_->{st} for @w;
my %bysys; push @{$bysys{$_->{sys}}},$_ for grep {$_->{metals}||$_->{fuel}} @w;
for my $cfg ([8,30],[8,40],[6,40],[8,999]) { my ($K,$R)=@$cfg;
  my ($s0,$h0,$m0,$ms,$fs)=state($K,$R,{});
  printf "\nfeeds %d worlds within %s ly: nothing bombed -> starving %d, holding %d; spare slots metals %d, fuel %d\n",$K,$R>900?"any":$R,$s0,$h0,$ms,$fs;
  my %dead; my $bombs=0; my %done; my $cur=$s0; my @line;
  while ($bombs < 20) { my ($best,$bg,$bcost,$bs)=(undef,-1,0,0);
    for my $sys (keys %bysys){ next if $done{$sys}; my %d2=%dead; $d2{$_->{id}}=1 for @{$bysys{$sys}}; my ($s)=state($K,$R,\%d2); my $cost=@{$bysys{$sys}};
      my $gain=($s-$cur)/$cost + 0.001/$cost; if($gain>$bg){$bg=$gain;$best=$sys;$bcost=$cost;$bs=$s} }
    last unless $best; $done{$best}=1; $dead{$_->{id}}=1 for @{$bysys{$best}}; $bombs+=$bcost; my ($s,$h,$m)=state($K,$R,\%dead); $cur=$s;
    push @line, sprintf("%2d bombs: %3d starving (%2.0f%% of strata) after %s", $bombs,$s,100*$m/$tot,$best);
  }
  print "   $_\n" for @line;
}
