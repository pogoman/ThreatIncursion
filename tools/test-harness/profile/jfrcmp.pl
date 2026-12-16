# jfrcmp.pl <early.tsv> <late.tsv> <secPerDayEarly> <secPerDayLate> [regex]: per-method cost in ms of CPU per game day, early vs late, biggest growth first
use strict; my ($fa,$fb,$sa,$sb,$re)=@ARGV; my (%A,%B,$ta,$tb);
for my $p ([$fa,\%A,\$ta],[$fb,\%B,\$tb]){ open my $h,'<',$p->[0] or die; while(<$h>){ chomp; my ($m,$i,$s)=split /\t/; if($m eq 'TOTAL'){ ${$p->[2]}=$i; next } $p->[1]{$m}=[$i,$s] } }
my %all=(%A,%B); my @r;
for my $m (keys %all){ next if $re && $m!~/$re/; my $ea=1000*$sa*($A{$m}?$A{$m}[0]:0)/$ta; my $eb=1000*$sb*($B{$m}?$B{$m}[0]:0)/$tb; push @r,[$eb-$ea,$ea,$eb,$m] }
printf "%9s %9s %9s  %s\n","early ms","late ms","growth","method (inclusive, ms of CPU a game day)";
my $i=0; for (sort { $b->[0]<=>$a->[0] } @r){ printf "%9.0f %9.0f %+9.0f  %s\n",$_->[1],$_->[2],$_->[0],$_->[3]; last if ++$i>=($ENV{N}||30) }
