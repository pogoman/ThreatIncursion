# jfrtop.pl <file.jfr> [n]: where the CPU samples of a Flight Recorder file fall; writes <file>.tsv (method, inclusive samples, self samples)
use strict; my ($f,$n)=@ARGV; $n||=25;
my $jfr='C:/Program Files (x86)/Fractal Softworks/Starsector/jre/bin/jfr.exe';
open my $h,'-|',qq{"$jfr" print --events jdk.ExecutionSample --stack-depth 120 "$f"} or die;
my (@st,$in,%inc,%self,$tot,$mod);
sub done { return unless @st; $tot++; $self{$st[0]}++; my %seen; for (@st){ $inc{$_}++ unless $seen{$_}++ } $mod++ if grep { /^threatinc\./ } @st; @st=() }
while(<$h>){ if(/^jdk\.ExecutionSample/){ done(); $in=0 } elsif(/stackTrace = \[/){ $in=1 } elsif($in && /^\s*\]/){ $in=0 }
  elsif($in && /^\s+(\S+?)\(/){ push @st,$1 } }
done(); die "no samples\n" unless $tot;
open my $o,'>',"$f.tsv" or die; print $o "TOTAL\t$tot\t$mod\n"; print $o "$_\t$inc{$_}\t".($self{$_}||0)."\n" for sort { $inc{$b}<=>$inc{$a} } keys %inc; close $o;
printf "%d samples; with the mod's code on the stack %d (%.0f%%)\n",$tot,$mod,100*$mod/$tot;
sub top { my ($t,$m,$re)=@_; print "-- $t\n"; my $i=0; for (sort { $m->{$b}<=>$m->{$a} } grep { !$re || /$re/ } keys %$m){ printf "  %5.1f%%  %s\n",100*$m->{$_}/$tot,$_; last if ++$i>=$n } }
top("inclusive, the mod",\%inc,qr/^threatinc\./); top("inclusive, the game",\%inc,qr/^com\.fs\./); top("self time, all",\%self);
