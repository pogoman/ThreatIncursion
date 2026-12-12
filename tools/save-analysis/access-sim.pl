# Accessibility-only route: vanilla's broadcast stays, the swarm density sets each world's shipping.
# perl access-sim.pl hives.tsv
# options per run: k units of shipping a doubling of density, ref (5 units there) fixed, calibrated or floating
# (c x the median world's density); accw: a world's strata count toward its neighbours' density x its own
# shipping / 10; bomb 'port' (port down: no imports, no exports, out of the density), 'ind' (industries
# down, out of the density, still imports), 'both'.
use strict; use warnings; $|=1;
my @w; while(<>){chomp; my @f=split /\t/,$_,-1; next unless $f[0] eq 'threat' && $f[10];
  my ($st)=$f[8]=~/\$threatinc_strata=([\d.]+)/; my ($x,$y)=split /,/,$f[10]; my $d=$f[7]=~/\S/?1:0;
  push @w,{id=>scalar(@w),sys=>$f[1],name=>$f[2],size=>$f[4],st=>$st//0,x=>$x/2000,y=>$y/2000,
    metals=>($f[5]=~/refining/&&!$d)?1:0, fuel=>($f[5]=~/fuelprod/&&!$d)?1:0}}
my $N=@w; my $RANGE=20; my @W;
for my $a (@w){ for my $b (@w){ next if $a==$b; my $ly=sqrt(($a->{x}-$b->{x})**2+($a->{y}-$b->{y})**2);
  push @{$W[$a->{id}]}, [$b->{id}, 1/(1+($ly/10)**2)] if $ly<=$RANGE } $W[$a->{id}] ||= [] }
my $tot=0; $tot+=$_->{st} for @w;
sub floorOf { 400*2**($_[0]-1) }
sub ship { my ($d,$p,$ref)=@_; return $p->{min} if $d<=0; my $u=5+$p->{k}*log($d/$ref)/log(2);
  $u=$p->{min} if $u<$p->{min}; $u=$p->{max} if $u>$p->{max}; int($u+1e-6) }
sub settle { my ($p,$bombed)=@_; my @st=map {$_->{st}} @w; my @sz=map {$_->{size}} @w; my %shr; my @u=(10) x $N;
  my $port=$p->{bomb} ne 'ind'; my $ind=$p->{bomb} ne 'port';
  if($port){ $u[$_]=0 for keys %$bombed }
  for my $it (1..80){ my $chg=0;
    my @den; for my $x (@w){ my $d=0; for my $e (@{$W[$x->{id}]}){ next if $bombed->{$e->[0]}; $d+=$st[$e->[0]]*$e->[1]*($p->{accw}?$u[$e->[0]]/10:1) } $den[$x->{id}]=$d }
    my $ref=$p->{ref}; if($p->{float}){ my @s=sort {$a<=>$b} grep {$_>0} @den; $ref=$p->{c}*$s[@s/2] } $p->{lastref}=$ref;
    for my $x (@w){ my $i=$x->{id}; my $nu=($port&&$bombed->{$i})?0:ship($den[$i],$p,$ref); if($nu!=$u[$i]){$u[$i]=$nu;$chg=1} }
    my ($em,$ef)=(0,0); for my $x (@w){ my $i=$x->{id}; next if $ind&&$bombed->{$i}; my $e=$sz[$i]<$u[$i]?$sz[$i]:$u[$i]; $em=$e if $x->{metals}&&$e>$em; $ef=$e if $x->{fuel}&&$e>$ef }
    for my $x (@w){ my $i=$x->{id}; my $s=$sz[$i]; my $dead=$ind&&$bombed->{$i}; my $lm=$x->{metals}&&!$dead; my $lf=$x->{fuel}&&!$dead;
      while($s>1){ my $am=$lm?$s:($em<$u[$i]?$em:$u[$i]); my $af=$lf?$s:($ef<$u[$i]?$ef:$u[$i]);
        my $short=($s>$am?$s-$am:0)+(($s-2)>$af?$s-2-$af:0); last if $short<2; $s-- }
      if($s<$sz[$i]){ $sz[$i]=$s; my $cap=floorOf($s+1)-1; $st[$i]=$cap if $st[$i]>$cap; $shr{$i}=1; $chg=1 } }
    last unless $chg }
  my $lost=0; $lost+=$w[$_]{st}-$st[$_] for 0..$N-1; my $others=grep {!$bombed->{$_}} keys %shr; return (scalar(keys %shr),$lost,$others) }
sub calibrate { my ($p)=@_; my $key=$p->{float}?'c':'ref'; my ($lo,$hi)=$p->{float}?(0.001,100):(100,5e7);
  for (1..36){ my $mid=sqrt($lo*$hi); $p->{$key}=$mid; my ($n)=settle($p,{}); if($n<=$p->{allow}){$lo=$mid}else{$hi=$mid} } $p->{$key}=$lo }
my @infl; for my $x (@w){ my $s=0; for my $e (@{$W[$x->{id}]}){ $s+=$e->[1] } $infl[$x->{id}]=$s*$x->{st} }
my @cand=(sort {$infl[$b]<=>$infl[$a]} 0..$N-1)[0..59];
for my $p (
  {name=>'as coded scale, density by accessibility, port down',k=>1,ref=>6400,accw=>1,bomb=>'port',fix=>1},
  {name=>'3 units a doubling, bombed worlds out of the density, industries down (the earlier run)',k=>3,accw=>0,bomb=>'ind',allow=>0},
  {name=>'3 units a doubling, density by accessibility, port down only',k=>3,accw=>1,bomb=>'port',allow=>0},
  {name=>'3 units a doubling, density by accessibility, port and industries down',k=>3,accw=>1,bomb=>'both',allow=>0},
  {name=>'2 units a doubling, density by accessibility, port down only',k=>2,accw=>1,bomb=>'port',allow=>0},
  {name=>'floating ref, 3 units a doubling, density by accessibility, port down only',k=>3,accw=>1,bomb=>'port',allow=>0,float=>1},
){ $p->{min}=2; $p->{max}=10; calibrate($p) unless $p->{fix};
  my ($n0,$l0)=settle($p,{}); printf "\n%s\n   ref %.0f%s: nothing bombed -> %d worlds shrink\n",$p->{name},$p->{lastref},$p->{float}?sprintf(" (c %.2f)",$p->{c}):'',$n0;
  my %b; my @out;
  for my $step (1..30){ my ($best,$bn,$bl,$bo)=(undef,-1,-1,0);
    for my $c (@cand){ next if $b{$c}; my %b2=(%b,$c=>1); my ($n,$l,$o)=settle($p,\%b2); if($n>$bn||($n==$bn&&$l>$bl)){($best,$bn,$bl,$bo)=($c,$n,$l,$o)} }
    $b{$best}=1; push @out,sprintf("%d:%d/%d(%.0f%%)",$step,$bn,$bo,100*$bl/$tot) if grep {$_==$step} 1,3,5,10,15,20,30 }
  print "   bombs:worlds shrinking/of them not bombed (strata lost)  @out\n";
}
