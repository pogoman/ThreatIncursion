use strict; use warnings;
my (%sx,%sy); open my $s,"<","systems.tsv" or die; while(<$s>){chomp;s/\r//;my($n,$x,$y)=split /\t/;$sx{$n}=$x;$sy{$n}=$y;} close $s;
my @w; open my $m,"<","markets.tsv" or die; while(<$m>){chomp;s/\r//;my($f,$n,$sz,$x,$y,$st,$sys,$acc)=split /\t/,$_,-1; next unless $f eq "threat"; push @w,{n=>$n,sys=>$sys,st=>$st,acc=>$acc,x=>$sx{$sys},y=>$sy{$sys}};} close $m;
sub ship { my $a=shift; my $u=int(($a/100+0.5)*10+1e-6); $u=0 if $u<0; return $u>10?1:$u/10; }
sub run { my ($useShare,$range,$selfW)=@_; my @d;
  for my $a (@w){ my $d=$a->{st}*$selfW; for my $b (@w){ next if $a==$b; my $ly=sqrt(($a->{x}-$b->{x})**2+($a->{y}-$b->{y})**2)/2000; next if $range>0 && $ly>$range; my $q=$ly/10; $d+=$b->{st}*($useShare?ship($b->{acc}):1)/(1+$q*$q);} push @d,$d; }
  my @s=sort{$a<=>$b}@d; my $ref=0.6*$s[@s/2]; my @acc=map{ my $v=0.3*log($_/$ref)/log(2); $v=-0.3 if $v<-0.3; $v=0.5 if $v>0.5; $v*100 }@d; return (\@d,\@acc,$ref); }
my ($d1,$a1,$r1)=run(1,20,1); my ($d0,$a0,$r0)=run(0,20,1);
my ($err,$n)=(0,0); for my $i (0..$#w){ $err+=abs($a1->[$i]-$w[$i]{acc}); $n++; }
printf "model with shipping share: ref %.0f (game logged 507,581-517,679); mean abs error vs logged accessibility %.1f points over %d worlds\n",$r1,$err/$n,$n;
printf "without the shipping share: ref %.0f\n",$r0;
my %seen; for my $name ("Alpha Rotanna III","Thalos","Ismara","Clarissa","Kydoimos","Leeloo","Eris","Beta Piscum I","Anyox","Alpha Al Bari IV","Lachaven"){ for my $i (0..$#w){ next unless $w[$i]{n} eq $name; printf "%-18s %-16s logged %4d%%  model %4.0f%%  density %8.0f | no share: %4.0f%%  density %8.0f\n",$name,$w[$i]{sys},$w[$i]{acc},$a1->[$i],$d1->[$i],$a0->[$i],$d0->[$i]; } }
my @b=(0)x6; my @c=(0)x6; for my $i (0..$#w){ for my $p ([$a1,\@b],[$a0,\@c]){ my $v=$p->[0][$i]; my $k=$v<=0?0:$v<10?1:$v<20?2:$v<30?3:$v<40?4:5; $p->[1][$k]++; } }
print "buckets <=0,1-9,10-19,20-29,30-39,40-50: with share @b | no share @c\n";
# what the east's own neighbourhood holds, unweighted, within 20 ly of Alpha Rotanna
my ($ar)=grep{$_->{n} eq "Alpha Rotanna III"}@w; my ($is)=grep{$_->{n} eq "Ismara"}@w;
for my $c ($ar,$is){ my ($tot,$wt)=(0,0); for my $b (@w){ my $ly=sqrt(($c->{x}-$b->{x})**2+($c->{y}-$b->{y})**2)/2000; next if $ly>20; $tot+=$b->{st}; $wt+=$b->{st}/(1+($ly/10)**2);} printf "%s: %.0f strata within 20 ly, %.0f after the distance falloff\n",$c->{n},$tot,$wt; }
